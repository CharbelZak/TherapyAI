# sessions/tasks.py
import os
import tempfile
import time
import json
from datetime import datetime, timedelta
import uuid

from celery import shared_task # Use shared_task or import 'celery' from celery_app.py
# from celery_app import celery # Alternative if you prefer explicit app instance

from azure.storage.blob import BlobServiceClient
from azure.cognitiveservices.speech import (
    SpeechConfig, AudioConfig, PropertyId, ServicePropertyChannel, ResultReason,
    ConversationTranscriber
)
import azure.cognitiveservices.speech as speechsdk
from pydub import AudioSegment

# Assuming these utils can be imported directly
from database.cosmos import processed_data_container, devices_container, get_user_by_id
from sessions.utils import analyze_sentiment, create_sentiment_chart
from notifications.fcm import send_fcm_notification
import config # Your centralized configuration

# --- Speech Config Initialization (can be done once globally or per task) ---
# This should ideally be configured once when the worker starts,
# but for simplicity, we might re-create it here or ensure it's thread-safe if global.
def get_speech_service_config():
    speech_cfg = SpeechConfig(subscription=config.SPEECH_KEY, region=config.SPEECH_REGION)
    speech_cfg.speech_recognition_language = config.SPEECH_RECOGNITION_LANGUAGE
    if config.SPEECH_DIARIZATION_ENABLED:
        speech_cfg.set_service_property(
            name="speechServiceConnection.diarizationEnabled",
            value="True",
            channel=ServicePropertyChannel.UriQueryParameter
        )
        speech_cfg.set_service_property(
            name="speechServiceConnection.audioChannelCount",
            value=config.SPEECH_AUDIO_CHANNEL_COUNT,
            channel=ServicePropertyChannel.UriQueryParameter
        )
        speech_cfg.set_service_property(
            name="speechServiceConnection.enableSeparateRecognitionPerChannel",
            value="True" if config.SPEECH_SEPARATE_RECOGNITION_PER_CHANNEL else "False",
            channel=ServicePropertyChannel.UriQueryParameter
        )
    return speech_cfg

# @celery.task(bind=True, max_retries=3, default_retry_delay=60)
@shared_task(bind=True, max_retries=3, default_retry_delay=60 * 2, acks_late=True) # acks_late=True for more reliability
def process_audio_task(self, processing_id: str, blob_url: str, therapist_id: str, patient_name_for_fcm: str):
    """
    Celery task to process uploaded audio: STT, Sentiment, Update DB, Notify.
    """
    print(f"[CELERY TASK {self.request.id}] Starting for Processing ID: {processing_id}, Blob: {blob_url}")
    
    temp_wav_path = None # Initialize for finally block

    try:
        # 1. Update status to PROCESSING in Cosmos DB (optional, or do it after download)
        #    Consider the atomicity of this if the task fails early.
        #    For now, let's assume we update after successful download.
        
        # 2. Download audio from Blob
        print(f"[CELERY TASK {self.request.id}] Downloading audio from {blob_url}")
        blob_service_client_task = BlobServiceClient.from_connection_string(config.AZURE_STORAGE_CONNECTION_STRING)
        
        # Extract blob name from URL (this needs to be robust)
        # Example: blob_url = "https://mystorage.blob.core.windows.net/audio-uploads/proc_id/filename.mp4"
        # A safer way is to pass container_name and blob_name to the task.
        # For now, assuming a simple split.
        url_parts = blob_url.split('/')
        blob_name_from_url = "/".join(url_parts[url_parts.index(config.AUDIO_UPLOAD_BLOB_CONTAINER_NAME)+1:])

        blob_client = blob_service_client_task.get_blob_client(
            container=config.AUDIO_UPLOAD_BLOB_CONTAINER_NAME,
            blob=blob_name_from_url
        )

        with tempfile.NamedTemporaryFile(suffix=".download", delete=False) as tmp_download_file:
            temp_download_path = tmp_download_file.name
            download_stream = blob_client.download_blob()
            tmp_download_file.write(download_stream.readall())
        
        # Ensure WAV format for Speech SDK
        temp_wav_path = temp_download_path + ".wav"
        print(f"[CELERY TASK {self.request.id}] Converting to WAV: {temp_wav_path}")
        audio_segment = AudioSegment.from_file(temp_download_path) # pydub auto-detects format
        audio_segment = audio_segment.set_channels(int(config.SPEECH_AUDIO_CHANNEL_COUNT)).set_frame_rate(16000).set_sample_width(2)
        audio_segment.export(temp_wav_path, format="wav")
        print(f"[CELERY TASK {self.request.id}] Audio converted and saved to {temp_wav_path}")
        
        # Update DB status after successful download and conversion
        try:
            # This needs to be a robust query based on your partition key for processed_data_container
            # Assuming 'therapist_id' is the PK or part of it for this item.
            # If 'id' (processing_id) is the PK, use that.
            item_doc = processed_data_container.read_item(item=processing_id, partition_key=therapist_id)
            item_doc["status"] = "PROCESSING_STT"
            processed_data_container.replace_item(item=item_doc["id"], body=item_doc)
        except Exception as db_exc:
            print(f"[CELERY TASK {self.request.id} DB ERROR] Could not update status to PROCESSING_STT for {processing_id}: {db_exc}")
            # Decide if this is a fatal error for the task.

        # 3. Perform Speech-to-Text and Diarization
        print(f"[CELERY TASK {self.request.id}] Starting STT and Diarization")
        speech_sdk_config = get_speech_service_config()
        audio_input_config = AudioConfig(filename=temp_wav_path)
        transcriber = ConversationTranscriber(speech_config=speech_sdk_config, audio_config=audio_input_config)

        transcribed_segments_from_sdk = []
        stt_done = False

        def format_timestamp_from_offset_ticks(offset_ticks):
            seconds = offset_ticks / 10_000_000
            return str(timedelta(seconds=round(seconds, 3)))

        def transcribed_handler(evt: speechsdk.SpeechRecognitionEventArgs):
            result = evt.result
            if result.reason == speechsdk.ResultReason.RecognizedSpeech:
                speaker_id_raw = result.speaker_id if hasattr(result, 'speaker_id') else "UnknownSpeaker"
                offset_seconds = result.offset / 10_000_000
                duration_seconds = result.duration / 10_000_000
                transcribed_segments_from_sdk.append({
                    "speaker_id_raw": speaker_id_raw,
                    "text": result.text,
                    "timestamp_str": format_timestamp_from_offset_ticks(result.offset),
                    "offset_seconds": offset_seconds,
                    "duration_seconds": duration_seconds
                })
            # elif result.reason == speechsdk.ResultReason.NoMatch:
            #     print(f"[STT NOMATCH] for {processing_id}")


        def session_stopped_handler(evt: speechsdk.SessionEventArgs):
            nonlocal stt_done
            print(f"[CELERY TASK {self.request.id} STT] Session stopped.")
            stt_done = True
        
        def canceled_handler(evt: speechsdk.SpeechRecognitionCanceledEventArgs):
            nonlocal stt_done
            print(f"[CELERY TASK {self.request.id} STT CANCELED] Reason={evt.reason}")
            if evt.reason == speechsdk.CancellationReason.Error:
                print(f"[CELERY TASK {self.request.id} STT CANCELED ErrorDetails]={evt.error_details}")
            stt_done = True

        transcriber.transcribed.connect(transcribed_handler)
        transcriber.session_stopped.connect(session_stopped_handler)
        transcriber.canceled.connect(canceled_handler)

        transcriber.start_transcribing_async().get()
        while not stt_done:
            time.sleep(0.5)
        transcriber.stop_transcribing_async().get()
        print(f"[CELERY TASK {self.request.id}] STT and Diarization completed.")

        # Speaker role assignment (simplified heuristic)
        speaker_map_internal = {}
        distinct_raw_speakers = sorted(list(set(seg["speaker_id_raw"] for seg in transcribed_segments_from_sdk if seg["speaker_id_raw"] != "UnknownSpeaker")))
        if len(distinct_raw_speakers) >= 2: # Assuming therapist is usually speaker 1 or channel 1
            speaker_map_internal[distinct_raw_speakers[0]] = "Therapist"
            speaker_map_internal[distinct_raw_speakers[1]] = "Patient"
        elif len(distinct_raw_speakers) == 1:
             speaker_map_internal[distinct_raw_speakers[0]] = "Patient"

        api_transcript_for_db = []
        patient_full_text_for_sentiment = []
        for seg in sorted(transcribed_segments_from_sdk, key=lambda x: x["offset_seconds"]):
            speaker_role = speaker_map_internal.get(seg["speaker_id_raw"], "AI_NOTE") # Default to AI_NOTE if unmapped
            api_transcript_for_db.append({
                "speaker": speaker_role,
                "text": seg["text"],
                "timestamp": seg["timestamp_str"]
            })
            if speaker_role == "Patient":
                patient_full_text_for_sentiment.append(seg["text"])
        
        therapist_speech_text = " ".join([s["text"] for s in api_transcript_for_db if s["speaker"] == "Therapist"])
        patient_speech_text = " ".join(patient_full_text_for_sentiment)

        # 4. Perform Sentiment Analysis
        print(f"[CELERY TASK {self.request.id}] Performing sentiment analysis.")
        patient_sentences = [s.strip() for s in patient_speech_text.split(".") if s.strip()] or ([patient_speech_text] if patient_speech_text else [])
        sentiment_confidence_scores_sdk = []
        sentiment_chart_b64_data = ""
        if patient_sentences:
            sentiment_confidence_scores_sdk = analyze_sentiment(patient_sentences)
            if sentiment_confidence_scores_sdk:
                sentiment_chart_b64_data = create_sentiment_chart(patient_sentences, sentiment_confidence_scores_sdk)
        
        # 5. Update processed_data_container with results
        print(f"[CELERY TASK {self.request.id}] Updating database with final results.")
        item_doc_final = processed_data_container.read_item(item=processing_id, partition_key=therapist_id)
        item_doc_final["status"] = "COMPLETED_PENDING_REVIEW"
        item_doc_final["pending_review"] = True
        item_doc_final["transcript_processed"] = api_transcript_for_db
        item_doc_final["therapist_speech"] = therapist_speech_text
        item_doc_final["patient_speech"] = patient_speech_text
        # item_doc_final["sentiment_scores_initial"] = [...] # Map confidence scores to sentences if needed for this field
        item_doc_final["sentiment_chart_initial"] = sentiment_chart_b64_data
        item_doc_final["processed_at"] = datetime.utcnow().isoformat()
        processed_data_container.replace_item(item=item_doc_final["id"], body=item_doc_final)
        print(f"[CELERY TASK {self.request.id}] Database updated successfully.")

        # 6. Send FCM Notification to Therapist
        print(f"[CELERY TASK {self.request.id}] Sending FCM notification to therapist {therapist_id}.")
        fcm_payload_data = {
            "notification_type": "SESSION_READY",
            "title": "Session Ready for Review",
            "body": f"The transcript for your session with {patient_name_for_fcm} is ready.",
            "dataId": processing_id
        }
        device_query_fcm = "SELECT * FROM c WHERE c.user_id = @uid"
        device_params_fcm = [{"name": "@uid", "value": therapist_id}]
        therapist_devices_fcm = list(devices_container.query_items(
            query=device_query_fcm, parameters=device_params_fcm, enable_cross_partition_query=True
        ))
        for device in therapist_devices_fcm:
            token = device.get("token")
            if token:
                send_fcm_notification(token, fcm_payload_data)
        print(f"[CELERY TASK {self.request.id}] FCM notification process completed.")
        return {"status": "SUCCESS", "processing_id": processing_id, "message": "Audio processed and notification sent."}

    except Exception as e:
        print(f"[CELERY TASK {self.request.id} ERROR] Processing failed for {processing_id}: {e}", exc_info=True)
        try:
            item_err = processed_data_container.read_item(item=processing_id, partition_key=therapist_id)
            item_err["status"] = "FAILED_PROCESSING"
            item_err["error_message"] = str(e)
            processed_data_container.replace_item(item=item_err["id"], body=item_err)
        except Exception as db_e_final:
            print(f"[CELERY TASK {self.request.id} DB ERROR] Could not update FAILED status for {processing_id}: {db_e_final}")
        # self.retry(exc=e) # This will make Celery retry the task
        raise # Re-raise the exception to mark the task as failed if not retrying further

    finally:
        if temp_download_path and os.path.exists(temp_download_path):
            os.remove(temp_download_path)
        if temp_wav_path and os.path.exists(temp_wav_path):
            os.remove(temp_wav_path)
        print(f"[CELERY TASK {self.request.id}] Cleanup complete for {processing_id}.")
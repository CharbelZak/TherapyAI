# worker/audio_processor.py (Conceptual - not directly part of Flask app deployment)
import json
import os
import tempfile
import time
from datetime import datetime, timedelta # For timestamp formatting
import uuid

# Azure SDKs
from azure.storage.blob import BlobServiceClient
from azure.cognitiveservices.speech import (
    SpeechConfig, AudioConfig, PropertyId, ServicePropertyChannel, ResultReason,
    SpeechRecognizer, ConversationTranscriber # Use ConversationTranscriber for diarization
)
import azure.cognitiveservices.speech as speechsdk # For ServicePropertyChannel
from pydub import AudioSegment

# Local project imports (if worker shares code, ensure Python path is set up)
# For an Azure Function, you might package these utilities or call another API.
from database.cosmos import processed_data_container, devices_container # Assuming direct DB access from worker
from sessions.utils import analyze_sentiment, create_sentiment_chart # Reusing sentiment logic
from notifications.fcm import send_fcm_notification
import config # Worker needs access to config

# --- Initialize SDKs (similar to how it's done in Flask app) ---
# Speech Config (should be more robustly initialized)
speech_service_config = SpeechConfig(subscription=config.SPEECH_KEY, region=config.SPEECH_REGION)
speech_service_config.speech_recognition_language = config.SPEECH_RECOGNITION_LANGUAGE
if config.SPEECH_DIARIZATION_ENABLED:
    speech_service_config.set_service_property(
        name="speechServiceConnection.diarizationEnabled",
        value="True",
        channel=ServicePropertyChannel.UriQueryParameter
    )
    # For diarization with ConversationTranscriber, other properties might be needed
    # speech_service_config.set_service_property("speechServiceConnection.displayWordTimings", "True", ServicePropertyChannel.UriQueryParameter)


def process_audio_message(msg_body: str): # msg_body is the string from the queue
    try:
        message_data = json.loads(msg_body)
        processing_id = message_data["processing_id"]
        blob_url = message_data["blob_url"]
        therapist_id = message_data["therapist_id"]
        patient_name_for_fcm = message_data.get("patient_name", "your patient")

        print(f"[WORKER] Processing ID: {processing_id}, Blob: {blob_url}")

        # 1. Update status to PROCESSING in Cosmos DB
        try:
            item = processed_data_container.read_item(item=processing_id, partition_key=therapist_id) # Assuming therapist_id is PK or queried appropriately
            item["status"] = "PROCESSING"
            processed_data_container.replace_item(item=item["id"], body=item)
        except Exception as e:
            print(f"[WORKER DB ERROR] Could not update status for {processing_id}: {e}")
            # Decide: retry, or mark as failed? For now, continue processing.

        # 2. Download audio from Blob
        blob_name = blob_url.split('/')[-1] # Simple way to get blob name
        container_name = blob_url.split('/')[-2]
        
        blob_service_client_worker = BlobServiceClient.from_connection_string(config.AZURE_STORAGE_CONNECTION_STRING)
        blob_client = blob_service_client_worker.get_blob_client(container=config.AUDIO_UPLOAD_BLOB_CONTAINER_NAME, blob=f"{processing_id}/{blob_name}") # More robust path

        with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as tmp_wav_file:
            wav_path = tmp_wav_file.name
            download_stream = blob_client.download_blob()
            tmp_wav_file.write(download_stream.readall())
        
        # (Optional: Convert if not already WAV, e.g., from M4A, MP4)
        # This part requires ffmpeg. pydub can handle it.
        # audio_segment = AudioSegment.from_file(wav_path) # auto-detects format
        # audio_segment = audio_segment.set_channels(int(config.SPEECH_AUDIO_CHANNEL_COUNT)).set_frame_rate(16000).set_sample_width(2)
        # audio_segment.export(wav_path, format="wav")
        # print(f"[WORKER] Audio converted/ensured WAV at {wav_path}")


        # 3. Perform Speech-to-Text and Diarization
        audio_input_config = AudioConfig(filename=wav_path)
        
        # Using ConversationTranscriber for Diarization
        transcriber = ConversationTranscriber(speech_config=speech_service_config, audio_config=audio_input_config)

        transcribed_segments = [] # To store {speaker_id, text, offset_seconds, duration_seconds}
        speaker_map_internal = {} # "Speaker_1" -> "Therapist" or "Patient"
        
        done = False

        def format_timestamp_from_offset(offset_ticks):
            seconds = offset_ticks / 10_000_000  # Convert 100-nanosecond units to seconds
            return str(timedelta(seconds=round(seconds, 3))) # HH:MM:SS.mmm

        def transcribed_cb(evt: speechsdk.SpeechRecognitionEventArgs):
            result = evt.result
            if result.reason == speechsdk.ResultReason.RecognizedSpeech:
                speaker_id_raw = result.speaker_id if hasattr(result, 'speaker_id') else "Unknown"
                # Offset is in 100s of nanoseconds. Duration too.
                offset_seconds = result.offset / 10_000_000
                duration_seconds = result.duration / 10_000_000
                
                transcribed_segments.append({
                    "speaker_id_raw": speaker_id_raw,
                    "text": result.text,
                    "timestamp_str": format_timestamp_from_offset(result.offset), # For API
                    "offset_seconds": offset_seconds, # For internal sorting/processing
                    "duration_seconds": duration_seconds
                })
                print(f"[WORKER STT] Speaker {speaker_id_raw}: {result.text} at {offset_seconds:.2f}s")
            elif result.reason == speechsdk.ResultReason.NoMatch:
                print(f"[WORKER STT] NOMATCH: Speech could not be recognized.")

        def session_stopped_cb(evt: speechsdk.SessionEventArgs):
            nonlocal done
            print(f"[WORKER STT] Session stopped.")
            done = True
        
        def canceled_cb(evt: speechsdk.SpeechRecognitionCanceledEventArgs):
            nonlocal done
            print(f"[WORKER STT] CANCELED: Reason={evt.reason}")
            if evt.reason == speechsdk.CancellationReason.Error:
                print(f"[WORKER STT] CANCELED: ErrorDetails={evt.error_details}")
            done = True

        transcriber.transcribed.connect(transcribed_cb)
        transcriber.session_stopped.connect(session_stopped_cb)
        transcriber.canceled.connect(canceled_cb)

        transcriber.start_transcribing_async().get()
        print("[WORKER STT] Transcription started. Waiting for completion...")
        while not done:
            time.sleep(0.5)
        transcriber.stop_transcribing_async().get()
        
        # Assign roles (Therapist/Patient) based on speaker order or channel if possible
        # This is a simplified heuristic. Real diarization might give more stable IDs.
        # If separate channel recognition was enabled and worked perfectly, result.channel gives channel number.
        # For now, assume two dominant speakers: first is therapist, second is patient.
        # This needs to be more robust in a real system (e.g., voice enrollment or explicit mapping).
        
        distinct_raw_speakers = sorted(list(set(seg["speaker_id_raw"] for seg in transcribed_segments if seg["speaker_id_raw"] != "Unknown")))
        if len(distinct_raw_speakers) >= 2:
            speaker_map_internal[distinct_raw_speakers[0]] = "Therapist" # Assumption
            speaker_map_internal[distinct_raw_speakers[1]] = "Patient"   # Assumption
        elif len(distinct_raw_speakers) == 1:
             speaker_map_internal[distinct_raw_speakers[0]] = "Patient" # Default to patient if only one speaker
        
        # Prepare transcript for `processed_data.transcript_processed`
        # API spec for /data/transcript/{dataId} GET (pg. 12) expects:
        # "transcript": [ { "speaker": "Patient | Therapist | AI_NOTE", "text": "...", "timestamp": "00:00:15.123" } ]
        api_transcript = []
        patient_full_text_for_sentiment = []
        for seg in sorted(transcribed_segments, key=lambda x: x["offset_seconds"]):
            speaker_role = speaker_map_internal.get(seg["speaker_id_raw"], "Unknown")
            api_transcript.append({
                "speaker": speaker_role,
                "text": seg["text"],
                "timestamp": seg["timestamp_str"] # Already formatted HH:MM:SS.mmm
            })
            if speaker_role == "Patient":
                patient_full_text_for_sentiment.append(seg["text"])

        patient_speech_text = " ".join(patient_full_text_for_sentiment)
        therapist_speech_text = " ".join([s["text"] for s in api_transcript if s["speaker"] == "Therapist"])

        # 4. Perform Sentiment Analysis (on patient's speech)
        # The `analyze_sentiment` function expects a list of sentences.
        # NLTK can be used for sentence tokenization if needed: from nltk.tokenize import sent_tokenize
        # For now, let's assume patient_speech_text can be split by periods or sent as a whole.
        # Or, analyze per transcribed segment if they are sentence-like.
        patient_sentences_for_sentiment = [s for s in patient_speech_text.split('.') if s.strip()] # Simple split
        if not patient_sentences_for_sentiment and patient_speech_text: # if no periods, treat whole as one sentence
            patient_sentences_for_sentiment = [patient_speech_text]

        sentiment_confidence_scores = []
        if patient_sentences_for_sentiment:
            sentiment_confidence_scores = analyze_sentiment(patient_sentences_for_sentiment) # From sessions.utils

        sentiment_chart_b64 = ""
        if patient_sentences_for_sentiment and sentiment_confidence_scores:
            sentiment_chart_b64 = create_sentiment_chart(patient_sentences_for_sentiment, sentiment_confidence_scores) # From sessions.utils

        # 5. Update processed_data_container with results
        item = processed_data_container.read_item(item=processing_id, partition_key=therapist_id)
        item["status"] = "COMPLETED_PENDING_REVIEW" # Or just "PENDING_REVIEW"
        item["pending_review"] = True # Explicitly set for /data/pending query
        item["transcript_processed"] = api_transcript # For therapist editing
        item["therapist_speech"] = therapist_speech_text
        item["patient_speech"] = patient_speech_text
        # Store overall sentiment if needed, or detailed per sentence for final session.
        # For now, let's store the detailed sentiment as per FinalSessionDetailResponse
        # item["sentiment_scores_initial"] = [...] # This requires mapping sentences to scores.
        item["sentiment_chart_initial"] = sentiment_chart_b64
        item["processed_at"] = datetime.utcnow().isoformat()
        processed_data_container.replace_item(item=item["id"], body=item)
        print(f"[WORKER] Processing complete for {processing_id}. Transcript and sentiment stored.")

        # 6. Send FCM Notification to Therapist
        # API spec for FCM payload (pg. 14): title, body, notification_type: "SESSION_READY", dataId
        fcm_payload = {
            "notification_type": "SESSION_READY",
            "title": "Session Ready for Review",
            "body": f"The transcript for your session with {patient_name_for_fcm} is ready.",
            "dataId": processing_id # This ID is used by client to fetch from /data/transcript/{dataId}
        }
        
        # Get therapist's device tokens
        device_query = "SELECT * FROM c WHERE c.user_id = @therapist_id" # Query for devices by therapist_id
        device_params = [{"name": "@therapist_id", "value": therapist_id}]
        therapist_devices = list(devices_container.query_items(
            query=device_query,
            parameters=device_params,
            enable_cross_partition_query=True # Assuming user_id might not be PK
        ))

        for device in therapist_devices:
            device_token = device.get("token")
            if device_token:
                print(f"[WORKER FCM] Sending SESSION_READY to therapist {therapist_id} device: {device_token[:10]}...")
                send_fcm_notification(device_token, fcm_payload) # from notifications.fcm

    except Exception as e:
        print(f"[WORKER ERROR] Failed to process message for {processing_id if 'processing_id' in locals() else 'unknown'}: {e}", exc_info=True)
        if 'processing_id' in locals() and 'therapist_id' in locals():
            try:
                item = processed_data_container.read_item(item=processing_id, partition_key=therapist_id)
                item["status"] = "FAILED_PROCESSING"
                item["error_message"] = str(e)
                processed_data_container.replace_item(item=item["id"], body=item)
            except Exception as db_e:
                print(f"[WORKER DB ERROR] Could not update status to FAILED for {processing_id}: {db_e}")
        # Consider dead-letter queue or retry logic
    finally:
        if 'wav_path' in locals() and os.path.exists(wav_path):
            os.remove(wav_path)
        print(f"[WORKER] Finished processing message for {processing_id if 'processing_id' in locals() else 'unknown'}.")

# This is how an Azure Function (Queue Trigger) would be invoked:
# def main(msg: func.QueueMessage) -> None:
#     logging.info('Python Queue trigger function processed a message: %s', msg.get_body().decode('utf-8'))
#     process_audio_message(msg.get_body().decode('utf-8'))
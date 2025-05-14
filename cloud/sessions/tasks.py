# sessions/tasks.py
import os
import tempfile
import time
import json
from datetime import datetime, timedelta
import uuid
from urllib.parse import urlparse
import logging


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
from database.cosmos import processed_data_container, devices_container, sessions_container, get_user_by_id
from sessions.utils import analyze_sentiment, create_sentiment_chart
from notifications.fcm import send_fcm_notification
import config 

logger = logging.getLogger(__name__)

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
@shared_task(bind=True, max_retries=3, default_retry_delay=60 * 2, acks_late=True)
def process_audio_task(self, processing_id: str, blob_url: str, therapist_id: str, patient_name_for_fcm: str):
    logger.info(f"[CELERY TASK {self.request.id}] Starting for Processing ID: {processing_id}, Blob: {blob_url}")
    temp_wav_path = None
    temp_download_path = None

    try:
        # 1. Download audio & Convert (Same as before)
        logger.info(f"[CELERY TASK {self.request.id}] Downloading audio from {blob_url}")
        blob_service_client_task = BlobServiceClient.from_connection_string(config.AZURE_STORAGE_CONNECTION_STRING)
        parsed_url = urlparse(blob_url)
        path_segments = parsed_url.path.strip('/').split('/')
        container_name_from_url = path_segments[0]
        blob_name_from_url = "/".join(path_segments[1:])
        
        blob_client = blob_service_client_task.get_blob_client(container=container_name_from_url, blob=blob_name_from_url)
        with tempfile.NamedTemporaryFile(suffix=".download", delete=False) as tmp_dl_file:
            temp_download_path = tmp_dl_file.name
            download_stream = blob_client.download_blob()
            tmp_dl_file.write(download_stream.readall())

        temp_wav_path = temp_download_path + ".wav"
        audio_segment = AudioSegment.from_file(temp_download_path)
        audio_segment = audio_segment.set_channels(int(config.SPEECH_AUDIO_CHANNEL_COUNT)).set_frame_rate(16000).set_sample_width(2)
        audio_segment.export(temp_wav_path, format="wav")
        logger.info(f"[CELERY TASK {self.request.id}] Audio converted and saved to {temp_wav_path}")

        try:
            # Assuming 'id' (processing_id) is the PK for processed_data_container
            item_doc = processed_data_container.read_item(item=processing_id, partition_key=processing_id)
            item_doc["status"] = "PROCESSING_STT"
            processed_data_container.replace_item(item=item_doc["id"], body=item_doc)
        except Exception as db_exc:
            logger.error(f"[CELERY TASK {self.request.id} DB ERROR] Could not update status to PROCESSING_STT for {processing_id}: {db_exc}", exc_info=True)

        # 2. Perform Speech-to-Text and Diarization (Same logic as before to get api_transcript_for_db, therapist_speech_text, patient_speech_text)
        logger.info(f"[CELERY TASK {self.request.id}] Starting STT and Diarization")
        # ... (Full STT logic copied from previous correct version) ...
        speech_sdk_config = get_speech_service_config()
        audio_input_config = AudioConfig(filename=temp_wav_path)
        transcriber = ConversationTranscriber(speech_config=speech_sdk_config, audio_config=audio_input_config)
        transcribed_segments_from_sdk = []
        stt_done = False
        def format_timestamp_from_offset_ticks(offset_ticks): seconds = offset_ticks / 10_000_000; return str(timedelta(seconds=round(seconds, 3)))
        def transcribed_handler(evt: speechsdk.SpeechRecognitionEventArgs):
            result = evt.result
            if result.reason == speechsdk.ResultReason.RecognizedSpeech:
                speaker_id_raw = result.speaker_id if hasattr(result, 'speaker_id') else "UnknownSpeaker"
                transcribed_segments_from_sdk.append({
                    "speaker_id_raw": speaker_id_raw, "text": result.text,
                    "timestamp_str": format_timestamp_from_offset_ticks(result.offset),
                    "offset_seconds": result.offset / 10_000_000, "duration_seconds": result.duration / 10_000_000
                })
        def session_stopped_handler(evt: speechsdk.SessionEventArgs): nonlocal stt_done; logger.info(f"[STT {self.request.id}] Session stopped."); stt_done = True
        def canceled_handler(evt: speechsdk.SpeechRecognitionCanceledEventArgs):
            nonlocal stt_done; logger.warning(f"[STT {self.request.id} CANCELED] Reason={evt.reason}");
            if evt.reason == speechsdk.CancellationReason.Error: logger.error(f"[STT {self.request.id} CANCELED ErrorDetails]={evt.error_details}")
            stt_done = True
        transcriber.transcribed.connect(transcribed_handler)
        transcriber.session_stopped.connect(session_stopped_handler)
        transcriber.canceled.connect(canceled_handler)
        transcriber.start_transcribing_async().get()
        while not stt_done: time.sleep(0.5)
        transcriber.stop_transcribing_async().get()
        logger.info(f"[CELERY TASK {self.request.id}] STT and Diarization completed.")
        speaker_map_internal = {}
        distinct_raw_speakers = sorted(list(set(seg["speaker_id_raw"] for seg in transcribed_segments_from_sdk if seg["speaker_id_raw"] != "UnknownSpeaker")))
        if len(distinct_raw_speakers) >= 2: speaker_map_internal[distinct_raw_speakers[0]] = "Therapist"; speaker_map_internal[distinct_raw_speakers[1]] = "Patient"
        elif len(distinct_raw_speakers) == 1: speaker_map_internal[distinct_raw_speakers[0]] = "Patient"
        api_transcript_for_db = []
        patient_full_text_list = []
        for seg in sorted(transcribed_segments_from_sdk, key=lambda x: x["offset_seconds"]):
            speaker_role = speaker_map_internal.get(seg["speaker_id_raw"], "AI_NOTE")
            api_transcript_for_db.append({"speaker": speaker_role, "text": seg["text"], "timestamp": seg["timestamp_str"]})
            if speaker_role == "Patient": patient_full_text_list.append(seg["text"])
        therapist_speech_text = " ".join([s["text"] for s in api_transcript_for_db if s["speaker"] == "Therapist"])
        patient_speech_text = " ".join(patient_full_text_list)
        # --- End of copied STT logic ---

        # 3. Update processed_data_container with STT results
        # NO sentiment analysis here.
        logger.info(f"[CELERY TASK {self.request.id}] Updating database with STT results for therapist review.")
        # Assuming 'id' (processing_id) is the PK
        item_to_review = processed_data_container.read_item(item=processing_id, partition_key=processing_id)
        item_to_review["status"] = "COMPLETED_PENDING_REVIEW"
        item_to_review["pending_review"] = True
        item_to_review["transcript_processed"] = api_transcript_for_db # This is what the therapist will edit
        item_to_review["therapist_speech_stt"] = therapist_speech_text # Raw STT output
        item_to_review["patient_speech_stt"] = patient_speech_text     # Raw STT output
        item_to_review["stt_processed_at"] = datetime.utcnow().isoformat()
        # Sentiment fields are NOT populated here. They will be added to sessions_container later.
        processed_data_container.replace_item(item=item_to_review["id"], body=item_to_review)
        logger.info(f"[CELERY TASK {self.request.id}] Database updated. Item ready for therapist review.")

        # 4. Send FCM Notification to Therapist (Same as before)
        logger.info(f"[CELERY TASK {self.request.id}] Sending FCM notification to therapist {therapist_id}.")
        fcm_payload_data = {
            "notification_type": "SESSION_READY", "title": "Session Ready for Review",
            "body": f"The transcript for your session with {patient_name_for_fcm} is ready.", "dataId": processing_id
        }
        # ... (FCM sending logic - NO CHANGES HERE) ...
        device_query_fcm = "SELECT * FROM c WHERE c.user_id = @uid"; device_params_fcm = [{"name": "@uid", "value": therapist_id}]
        therapist_devices_fcm = list(devices_container.query_items(query=device_query_fcm, parameters=device_params_fcm, enable_cross_partition_query=True))
        for device in therapist_devices_fcm:
            token = device.get("token");
            if token: send_fcm_notification(token, fcm_payload_data)
        logger.info(f"[CELERY TASK {self.request.id}] FCM notification process completed.")
        
        return {"status": "SUCCESS", "processing_id": processing_id, "message": "STT complete, transcript ready for therapist review."}

    except Exception as e:
        logger.error(f"[CELERY TASK {self.request.id} ERROR] Processing failed for {processing_id}: {e}", exc_info=True)
        try:
            # Assuming 'id' (processing_id) is the PK
            item_err = processed_data_container.read_item(item=processing_id, partition_key=processing_id)
            item_err["status"] = "FAILED_STT_PROCESSING"
            item_err["error_message"] = str(e)
            processed_data_container.replace_item(item=item_err["id"], body=item_err)
        except Exception as db_e_final:
            logger.error(f"[CELERY TASK {self.request.id} DB ERROR] Could not update FAILED status for {processing_id}: {db_e_final}", exc_info=True)
        raise
    finally:
        if temp_download_path and os.path.exists(temp_download_path): os.remove(temp_download_path)
        if temp_wav_path and os.path.exists(temp_wav_path): os.remove(temp_wav_path)
        logger.info(f"[CELERY TASK {self.request.id}] Cleanup complete for {processing_id}.")



@shared_task(bind=True, max_retries=3, default_retry_delay=60) # New task
def analyze_final_transcript_task(self, processing_id: str, final_edited_patient_speech_segments: list[str], therapist_id_for_lookup: str):
    logger.info(f"[CELERY SENTIMENT TASK {self.request.id}] Starting for Processing ID: {processing_id}")

    try:
        # 1. Perform Sentiment Analysis (logic moved from data/routes.py)
        final_analyzed_sentiment_scores = []
        final_sentiment_chart_b64 = ""
        final_overall_positive, final_overall_neutral, final_overall_negative = 0.0, 0.0, 0.0

        if final_edited_patient_speech_segments:
            logger.info(f"[CELERY SENTIMENT TASK {self.request.id}] Analyzing {len(final_edited_patient_speech_segments)} patient speech segments.")
            raw_sdk_sentiment_scores = analyze_sentiment(final_edited_patient_speech_segments) # From sessions.utils
            for i, text_segment in enumerate(final_edited_patient_speech_segments):
                if i < len(raw_sdk_sentiment_scores):
                    sdk_score = raw_sdk_sentiment_scores[i]
                    final_analyzed_sentiment_scores.append({
                        "sentence": text_segment,
                        "positive": round(sdk_score.positive, 3),
                        "neutral": round(sdk_score.neutral, 3),
                        "negative": round(sdk_score.negative, 3)
                    })
            if final_analyzed_sentiment_scores:
                final_sentiment_chart_b64 = create_sentiment_chart(
                    [s['sentence'] for s in final_analyzed_sentiment_scores], raw_sdk_sentiment_scores
                )
                final_overall_positive = round(sum(s['positive'] for s in final_analyzed_sentiment_scores) / len(final_analyzed_sentiment_scores), 3)
                final_overall_neutral = round(sum(s['neutral'] for s in final_analyzed_sentiment_scores) / len(final_analyzed_sentiment_scores), 3)
                final_overall_negative = round(sum(s['negative'] for s in final_analyzed_sentiment_scores) / len(final_analyzed_sentiment_scores), 3)
        logger.info(f"[CELERY SENTIMENT TASK {self.request.id}] Sentiment analysis complete. Overall Positive: {final_overall_positive}")

        # 2. Read the corresponding processed_item to get other details
        # Assuming 'id' (processing_id) is the PK for processed_data_container
        processed_item = processed_data_container.read_item(item=processing_id, partition_key=processing_id)
        
        # Get the full edited transcript (not just patient parts) from processed_item
        # This was stored by the PUT /data/transcript route before calling this task
        full_final_edited_transcript = processed_item.get("final_transcript_edited_payload", [])


        # 3. Create the NEW document for 'sessions_container'
        session_id_for_final_doc = processing_id
        
        therapist_details = get_user_by_id(processed_item.get("therapist_id")) # therapist_id_for_lookup can be used too
        patient_details = get_user_by_id(processed_item.get("patient_id"))

        final_session_doc = {
            "id": session_id_for_final_doc,
            "sessionId": session_id_for_final_doc,
            "therapist_id": processed_item.get("therapist_id"),
            "therapist_email": therapist_details.get("email") if therapist_details else processed_item.get("therapist_email"),
            "therapist_name": therapist_details.get("userFullName") if therapist_details else "N/A",
            "patient_id": processed_item.get("patient_id"),
            "patient_email": patient_details.get("email") if patient_details else processed_item.get("patient_email"),
            "patient_name": processed_item.get("patient_name"),
            "patient_date_of_birth": patient_details.get("dateOfBirth") if patient_details else "N/A",
            "treatment_date": processed_item.get("session_date"),
            "therapist_speech": " ".join([seg.get("text","") for seg in full_final_edited_transcript if seg.get("speaker","").lower() == "therapist"]),
            "patient_speech": " ".join(final_edited_patient_speech_segments), # This is what was analyzed
            "summary": processed_item.get("summary_final_edit", processed_item.get("summary_initial", "")), # Use summary from processed_item
            "timed_notes": processed_item.get("timedNotes_final_edit", processed_item.get("timedNotes_initial", [])),
            "generalNotes": processed_item.get("generalNotes_final_edit", processed_item.get("generalNotes_initial", [])),
            "sentiment_scores": final_analyzed_sentiment_scores,
            "positive": final_overall_positive,
            "neutral": final_overall_neutral,
            "negative": final_overall_negative,
            "sentiment_chart_base64": final_sentiment_chart_b64,
            "finalized_at": datetime.utcnow().isoformat(), # This is the true finalization time
            "original_processed_data_id": processing_id
        }
        sessions_container.upsert_item(body=final_session_doc)
        logger.info(f"[CELERY SENTIMENT TASK {self.request.id}] Final session document created/updated in sessions_container for ID: {session_id_for_final_doc}")

        # 4. Update status of the item in 'processed_data_container'
        processed_item["status"] = "ARCHIVED_FINALIZED"
        processed_item["pending_review"] = False # No longer pending
        processed_item["final_session_id"] = session_id_for_final_doc
        processed_item["sentiment_analysis_completed_at"] = datetime.utcnow().isoformat()
        processed_data_container.replace_item(item=processed_item["id"], body=processed_item)
        logger.info(f"[CELERY SENTIMENT TASK {self.request.id}] Processed data item {processing_id} status updated to ARCHIVED_FINALIZED.")

        # Optional: Notify therapist that full processing is complete.
        # fcm_payload_final = {"notification_type": "SESSION_FULLY_FINALIZED", ... , "dataId": session_id_for_final_doc}
        # ... (send FCM) ...

        return {"status": "SUCCESS", "final_session_id": session_id_for_final_doc}

    except Exception as e:
        logger.error(f"[CELERY SENTIMENT TASK {self.request.id} ERROR] Final sentiment analysis failed for {processing_id}: {e}", exc_info=True)
        try:
            # Assuming 'id' (processing_id) is the PK
            item_err = processed_data_container.read_item(item=processing_id, partition_key=processing_id)
            item_err["status"] = "FAILED_FINAL_SENTIMENT_ANALYSIS"
            item_err["error_message_sentiment"] = str(e) # Add specific error field
            processed_data_container.replace_item(item=item_err["id"], body=item_err)
        except Exception as db_e:
            logger.error(f"[CELERY SENTIMENT TASK {self.request.id} DB ERROR] Could not update FAILED status for {processing_id}: {db_e}", exc_info=True)
        raise # Re-raise to mark task as FAILED in Celery
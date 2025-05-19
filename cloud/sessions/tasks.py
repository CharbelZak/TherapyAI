# sessions/tasks.py
import os
import tempfile
import time
import json
from datetime import datetime, timedelta, timezone
import uuid
import logging
from io import BytesIO

from celery import shared_task
from celery_app import celery
from azure.storage.blob import BlobServiceClient
from azure.cognitiveservices.speech import (
    SpeechConfig, AudioConfig, ServicePropertyChannel, OutputFormat, ResultReason, CancellationReason,
    SpeechRecognitionEventArgs, SessionEventArgs, SpeechRecognitionCanceledEventArgs
)
import azure.cognitiveservices.speech as speechsdk
from pydub import AudioSegment 

from azure.core.exceptions import ResourceNotFoundError as AzureBlobResourceNotFoundError


from database.cosmos import ( 
    session_processing_data_container, 
    session_headers_container, 
    session_details_container,
    devices_container, 
    users_container 
)
from azure.cosmos import exceptions as cosmos_exceptions


from sessions.utils import analyze_sentiment
from notifications.fcm import send_fcm_notification
import config 

logger = logging.getLogger(__name__)

def format_timestamp_from_ticks(ticks: int) -> str: # Keep this helper
    if ticks is None: return "0:00:00.000"
    seconds_float = ticks / 10_000_000.0
    td = timedelta(seconds=seconds_float)
    total_seconds_int = int(td.total_seconds())
    hours = total_seconds_int // 3600
    minutes = (total_seconds_int % 3600) // 60
    secs = total_seconds_int % 60
    milliseconds = td.microseconds // 1000
    return f"{hours:01}:{minutes:02}:{secs:02}.{milliseconds:03}"

def get_speech_service_config_for_task(): # Keep this helper
    speech_cfg = SpeechConfig(subscription=config.SPEECH_KEY, region=config.SPEECH_REGION)
    speech_cfg.speech_recognition_language = config.SPEECH_RECOGNITION_LANGUAGE
    speech_cfg.output_format = OutputFormat.Detailed
    speech_cfg.request_word_level_timestamps()
    return speech_cfg

@celery.task(bind=True)
def simple_test_task(self, x, y):
    logger.info(f"[SIMPLE TEST TASK {self.request.id}] Received: x={x}, y={y}. Returning sum.")
    return x + y


@celery.task(bind=True, max_retries=3, default_retry_delay=120, acks_late=True, time_limit=1200)
def process_audio_stt_task(self, processing_id: str):
    logger.info(f"[STT TASK {self.request.id}] Starting for Processing ID: {processing_id}")
    downloaded_raw_audio_path = None
    converted_wav_path = None   

    try:
        # Read processing_item using processing_id as item ID and partition key
        processing_item = session_processing_data_container.read_item(item=processing_id, partition_key=processing_id)
        
        # Get therapist_id for header's partition key
        therapist_id_for_header_pk = processing_item.get("therapist_id")
        if not therapist_id_for_header_pk:
            logger.error(f"[STT TASK {self.request.id}] Therapist ID missing in processing_item for {processing_id}. Cannot update header.")
            raise ValueError(f"Therapist ID missing for processing_id {processing_id}")

        current_status = processing_item.get("status")
        if current_status != "QUEUED_FOR_CELERY_STT":
            logger.warning(f"[STT TASK {self.request.id}] Task for {processing_id} received but status is '{current_status}', not 'QUEUED_FOR_CELERY_STT'. Aborting if already processed or failed.")
            if current_status in ["PROCESSING_STT", "COMPLETED_PENDING_REVIEW", "FAILED_STT_PROCESSING"]: # Avoid reprocessing
                 return {"status": "SKIPPED_WRONG_STATE", "processing_id": processing_id, "current_status": current_status}

        # Update status in processing_item
        processing_item["status"] = "PROCESSING_STT"
        processing_item["task_stt_id"] = self.request.id # Store Celery task ID
        session_processing_data_container.replace_item(item=processing_item["id"], body=processing_item)
        
        # Update status in header_item
        try:
            header_item = session_headers_container.read_item(item=processing_id, partition_key=therapist_id_for_header_pk)
            header_item["status"] = "PROCESSING_STT"
            header_item["last_updated_at"] = datetime.now(timezone.utc).isoformat()
            session_headers_container.replace_item(item=header_item["id"], body=header_item)
        except cosmos_exceptions.CosmosResourceNotFoundError:
            logger.error(f"[STT TASK {self.request.id}] Header item {processing_id} with PK {therapist_id_for_header_pk} not found for STT start update.")
            # Decide if this is critical. For now, log and continue.
        except Exception as e_h_start:
            logger.warning(f"[STT TASK {self.request.id}] Error updating header for {processing_id} at STT start: {e_h_start}", exc_info=True)

        # 1. Download Raw Audio from Blob (decrypted audio from client)
        logger.info(f"[STT TASK {self.request.id}] Downloading raw audio from blob: {processing_item['blob_name']}")
        blob_service_client_task = BlobServiceClient.from_connection_string(config.AZURE_STORAGE_CONNECTION_STRING)
        blob_client = blob_service_client_task.get_blob_client(
            container=processing_item["blob_container_name"], 
            blob=processing_item["blob_name"]
        )
        
        try:
            raw_audio_blob_bytes = blob_client.download_blob().readall()
        except AzureBlobResourceNotFoundError:
            logger.error(f"[STT TASK {self.request.id}] Blob not found: {processing_item['blob_name']} in container {processing_item['blob_container_name']}")
            raise # Re-raise to fail the task
        
        logger.info(f"[STT TASK {self.request.id}] Raw audio downloaded. Size: {len(raw_audio_blob_bytes)} bytes.")

        # 2. Convert raw audio to WAV
        original_filename = processing_item.get("original_filename", "audio.dat")
        file_ext = os.path.splitext(original_filename)[1].lower().replace(".", "") or "m4a" # Default to m4a if no ext

        # Create temp files correctly within a 'with' block for automatic cleanup on exit/error
        with tempfile.NamedTemporaryFile(suffix=f".{file_ext}", delete=False) as tmp_raw_file_obj, \
             tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as tmp_wav_file_obj:
            downloaded_raw_audio_path = tmp_raw_file_obj.name
            converted_wav_path = tmp_wav_file_obj.name
        
        try:
            with open(downloaded_raw_audio_path, 'wb') as f_raw:
                f_raw.write(raw_audio_blob_bytes)
            
            logger.info(f"[STT TASK {self.request.id}] Attempting to convert '{downloaded_raw_audio_path}' (ext: {file_ext}) to WAV '{converted_wav_path}'.")
            audio_segment = AudioSegment.from_file(downloaded_raw_audio_path) # pydub infers format
            
            target_channels = int(config.SPEECH_AUDIO_CHANNEL_COUNT)
            audio_segment = audio_segment.set_frame_rate(16000).set_sample_width(2)
            if audio_segment.channels != target_channels:
                audio_segment = audio_segment.set_channels(target_channels)
            
            audio_segment.export(converted_wav_path, format="wav")
            logger.info(f"[STT TASK {self.request.id}] Audio converted to WAV: {converted_wav_path}, Channels: {target_channels}, Duration: {len(audio_segment)/1000.0}s")
        except Exception as conversion_err:
            logger.error(f"[STT TASK {self.request.id}] Error converting audio to WAV: {conversion_err}", exc_info=True)
            raise # Re-raise to fail the task and trigger retry/error handling

        # 3. Perform Speech-to-Text
        
        logger.info(f"[STT TASK {self.request.id}] Starting STT with ConversationTranscriber using {converted_wav_path}.")
        speech_sdk_config_for_task = get_speech_service_config_for_task()
        audio_input_config = AudioConfig(filename=converted_wav_path)
        
        transcriber = speechsdk.transcription.ConversationTranscriber(speech_config=speech_sdk_config_for_task, audio_config=audio_input_config)

        stt_results_list = [] 
        stt_completed_event = speechsdk.EventSignal()
        stt_cancellation_details = None # Variable to store cancellation details

        def recognized_cb(evt: SpeechRecognitionEventArgs):
            if evt.result.reason == ResultReason.RecognizedSpeech:
                json_result_str = evt.result.properties.get(speechsdk.PropertyId.SpeechServiceResponse_JsonResult)
                try:
                    json_result = json.loads(json_result_str)
                    stt_results_list.append({
                        "speaker_id": evt.result.speaker_id if hasattr(evt.result, 'speaker_id') else "Unknown", # speaker_id for ConversationTranscriber
                        "text": json_result.get("DisplayText", evt.result.text), 
                        "offset_ticks": json_result.get("OffsetInTicks"), # Offset from WordLevel timing
                        "duration_ticks": json_result.get("DurationInTicks"), # Duration from WordLevel timing
                    })
                except json.JSONDecodeError:
                     logger.error(f"[STT CB] JSONDecodeError for: {json_result_str}")
                     stt_results_list.append({ # Fallback if JSON parsing fails
                        "speaker_id": evt.result.speaker_id if hasattr(evt.result, 'speaker_id') else "Unknown",
                        "text": evt.result.text, "offset_ticks": None, "duration_ticks": None,
                    })
            elif evt.result.reason == ResultReason.NoMatch:
                logger.debug(f"[STT CB] NoMatch for input.")

        def session_stopped_cb(evt: SessionEventArgs): 
            logger.info(f"[STT CB] Session stopped. SessionId: {evt.session_id}")
            stt_completed_event.signal()

        def canceled_cb(evt: SpeechRecognitionCanceledEventArgs):
            nonlocal stt_cancellation_details # Ensure this variable is from the outer scope
            logger.warning(f"[STT CB CANCELED] Reason={evt.reason}, SessionId: {evt.session_id}")
            if evt.reason == CancellationReason.Error:
                stt_cancellation_details = f"STT Error ({evt.error_code}): {evt.error_details}"
                logger.error(f"[STT CB CANCELED] ErrorDetails: {evt.error_details}")
            stt_completed_event.signal()

        transcriber.transcribed.connect(recognized_cb)
        transcriber.session_stopped.connect(session_stopped_cb)
        transcriber.canceled.connect(canceled_cb)

        transcriber.start_transcribing_async().get() # Wait for start
        logger.info(f"[STT TASK {self.request.id}] Transcription session started, waiting for completion signal...")
        
        if not stt_completed_event.wait_for_signaled(timeout_seconds=config.SPEECH_STT_TIMEOUT_SECONDS or 600): # Use config or default
            logger.warning(f"[STT TASK {self.request.id}] STT process timed out for {processing_id}. Attempting to stop.")
            transcriber.stop_transcribing_async().get() # Wait for stop
            raise TimeoutError(f"STT process timed out for {processing_id}.")
        
        transcriber.stop_transcribing_async().get() # Ensure it's stopped if signaled normally
        logger.info(f"[STT TASK {self.request.id}] Transcription session stopped for {processing_id}.")
        
        if stt_cancellation_details: 
            logger.error(f"[STT TASK {self.request.id}] STT failed due to cancellation: {stt_cancellation_details} for {processing_id}")
            raise Exception(stt_cancellation_details)
        
        if not stt_results_list:
             logger.warning(f"[STT TASK {self.request.id}] STT completed but produced no transcript segments for {processing_id}. Check audio quality or speech content.")
             # Potentially raise an error or handle as an empty transcript

        logger.info(f"[STT TASK {self.request.id}] STT completed. Received {len(stt_results_list)} segments for {processing_id}.")

        # Process STT results (speaker mapping, api_transcript_for_db, etc.)
        speaker_role_map = {}
        distinct_speaker_ids = sorted(list(set(res["speaker_id"] for res in stt_results_list if res["speaker_id"] and res["speaker_id"] != "Unknown")))
        
        # More robust speaker mapping might be needed. This is a simple heuristic.
        if len(distinct_speaker_ids) > 0: speaker_role_map[distinct_speaker_ids[0]] = "Therapist" # Or speaker1
        if len(distinct_speaker_ids) > 1: speaker_role_map[distinct_speaker_ids[1]] = "Patient"   # Or speaker2
        # Any other speaker_ids will default to "Unknown" or their original ID if not mapped.

        api_transcript_for_db = []
        full_therapist_speech_list = []
        full_patient_speech_list = []
        for res_idx, res in enumerate(stt_results_list):
            role = speaker_role_map.get(res["speaker_id"], f"Speaker {res['speaker_id']}" if res["speaker_id"] != "Unknown" else f"UnknownSpeaker_{res_idx+1}")
            text = res["text"]
            timestamp_str = format_timestamp_from_ticks(res["offset_ticks"])
            api_transcript_for_db.append({"speaker": role, "text": text, "timestamp": timestamp_str})
            if role == "Therapist": full_therapist_speech_list.append(text)
            elif role == "Patient": full_patient_speech_list.append(text)

        # 4. Update Database
        processing_item_db_update = session_processing_data_container.read_item(item=processing_id, partition_key=processing_id) # Re-read to avoid optimistic concurrency issues if any
        processing_item_db_update["transcript_processed"] = api_transcript_for_db
        processing_item_db_update["therapist_speech_stt"] = " ".join(full_therapist_speech_list).strip()
        processing_item_db_update["patient_speech_stt"] = " ".join(full_patient_speech_list).strip()
        processing_item_db_update["status"] = "COMPLETED_PENDING_REVIEW"
        processing_item_db_update["stt_processed_at"] = datetime.now(timezone.utc).isoformat()
        session_processing_data_container.replace_item(item=processing_item_db_update["id"], body=processing_item_db_update)

        header_item_final_update = session_headers_container.read_item(item=processing_id, partition_key=therapist_id_for_header_pk)
        header_item_final_update["status"] = "COMPLETED_PENDING_REVIEW"
        header_item_final_update["last_updated_at"] = processing_item_db_update["stt_processed_at"]
        session_headers_container.replace_item(item=header_item_final_update["id"], body=header_item_final_update)

        # 5. Send FCM Notification (if therapist device is registered)
        fcm_title = "Session Ready for Review"
        fcm_body = f"Transcript for session with {processing_item_db_update.get('patient_name', 'patient')} on {processing_item_db_update.get('session_date', 'unknown date')} is ready."
        fcm_data_payload = {"notification_type": "SESSION_READY", "dataId": processing_id} # Changed type for consistency
        try:
            # PK for devices_container is user_id (therapist_id_for_header_pk)
            therapist_device = devices_container.read_item(item=therapist_id_for_header_pk, partition_key=therapist_id_for_header_pk)
            if therapist_device and therapist_device.get("fcm_token"):
                from notifications.fcm import send_fcm_notification # Assuming you rename your new fcm function
                send_fcm_notification(
                    project_id=config.FIREBASE_PROJECT_ID,
                    service_account_file=config.GOOGLE_APPLICATION_CREDENTIALS,
                    device_token=therapist_device["fcm_token"],
                    title=fcm_title,
                    body=fcm_body,
                    data_payload=fcm_data_payload
                )
                logger.info(f"[STT TASK {self.request.id}] FCM notification sent to therapist {therapist_id_for_header_pk} for session {processing_id}.")
            else:
                logger.info(f"[STT TASK {self.request.id}] No FCM token for therapist {therapist_id_for_header_pk}, notification not sent for session {processing_id}.")
        except cosmos_exceptions.CosmosResourceNotFoundError:
            logger.warning(f"[STT TASK {self.request.id}] No device registered for therapist {therapist_id_for_header_pk} for FCM (session {processing_id}).")
        except Exception as e_fcm: 
            logger.error(f"[STT TASK {self.request.id}] Error sending FCM for session {processing_id}: {e_fcm}", exc_info=True)
        
        # 6. Clean up temporary files
        if downloaded_raw_audio_path and os.path.exists(downloaded_raw_audio_path):
            try: 
                os.remove(downloaded_raw_audio_path)
                logger.info(f"[STT TASK {self.request.id}] Cleaned up temp file: {downloaded_raw_audio_path}")
            except Exception as e_clean: 
                logger.error(f"[STT TASK {self.request.id}] Error cleaning up {downloaded_raw_audio_path}: {e_clean}")


        logger.info(f"[STT TASK {self.request.id}] Successfully processed STT for {processing_id}")
        return {"status": "SUCCESS", "processing_id": processing_id, "message": "STT complete, ready for review."}

    except Exception as e: # Broader exception handling
        task_id = self.request.id or "UNKNOWN_TASK_ID"
        logger.error(f"[STT TASK {task_id} ERROR] Main processing failed for {processing_id}: {e}", exc_info=True)
        try: 
            # Read processing_item, PK is processing_id
            proc_item_fail = session_processing_data_container.read_item(item=processing_id, partition_key=processing_id)
            proc_item_fail["status"] = "FAILED_STT_PROCESSING"
            proc_item_fail["error_message_stt"] = str(e)[:1000] # Store error
            proc_item_fail["task_stt_id"] = task_id
            session_processing_data_container.replace_item(item=proc_item_fail["id"], body=proc_item_fail)
            
            therapist_id_for_header_pk_err = proc_item_fail.get("therapist_id")
            if therapist_id_for_header_pk_err:
                try:
                    head_item_fail = session_headers_container.read_item(item=processing_id, partition_key=therapist_id_for_header_pk_err)
                    head_item_fail["status"] = "FAILED_STT_PROCESSING"
                    head_item_fail["last_updated_at"] = datetime.now(timezone.utc).isoformat()
                    session_headers_container.replace_item(item=head_item_fail["id"], body=head_item_fail)
                except cosmos_exceptions.CosmosResourceNotFoundError:
                     logger.error(f"[STT TASK {task_id} DB_ERROR] Header item {processing_id} with PK {therapist_id_for_header_pk_err} not found for FAILED_STT update.")
                except Exception as db_e_h_final:
                    logger.error(f"[STT TASK {task_id} DB_ERROR] Could not update FAILED_STT status for header {processing_id}: {db_e_h_final}", exc_info=True)
            else:
                logger.error(f"[STT TASK {task_id} DB_ERROR] Therapist ID missing in failed processing_item {processing_id}. Cannot update header.")

        except cosmos_exceptions.CosmosResourceNotFoundError:
            logger.error(f"[STT TASK {task_id} DB_ERROR] Processing item {processing_id} not found during error handling.")
        except Exception as db_e_final:
            logger.error(f"[STT TASK {task_id} DB_ERROR] Could not update FAILED_STT status for processing_item {processing_id}: {db_e_final}", exc_info=True)
        
        # Celery will retry based on max_retries if not a soft timeout or specific non-retryable error
        raise # Re-raise the original exception to trigger Celery's retry mechanism or mark as failed
    finally:
        # Ensure temporary files are cleaned up
        for path_to_clean in [downloaded_raw_audio_path, converted_wav_path]:
            if path_to_clean and os.path.exists(path_to_clean):
                try: 
                    os.remove(path_to_clean)
                    logger.info(f"[STT TASK {self.request.id if self.request else 'N/A'}] Cleaned up temp file: {path_to_clean}")
                except Exception as e_clean: 
                    logger.error(f"[STT TASK {self.request.id if self.request else 'N/A'}] Error cleaning up {path_to_clean}: {e_clean}")
        logger.info(f"[STT TASK {self.request.id if self.request else 'N/A'}] Cleanup for {processing_id} finished.")


@celery.task(bind=True, max_retries=3, default_retry_delay=60, acks_late=True, time_limit=300)
def finalize_session_task(self, processing_id: str):
    logger.info(f"[FINALIZE TASK {self.request.id}] Starting for Processing ID: {processing_id}")
    try:
        processing_item = session_processing_data_container.read_item(item=processing_id, partition_key=processing_id)
        therapist_id_pk = processing_item["therapist_id"]

        if processing_item.get("status") != "PENDING_FINAL_SENTIMENT_ANALYSIS":
            logger.warning(f"[FINALIZE TASK] Item {processing_id} not PENDING_FINAL_SENTIMENT_ANALYSIS. Status: {processing_item.get('status')}. Skipping.")
            return {"status": "SKIPPED", "message": "Not in correct state for finalization."}

        final_edited_transcript_segments = processing_item.get("final_transcript_edited_payload", [])
        if not isinstance(final_edited_transcript_segments, list):
            raise ValueError("Final transcript payload is malformed.")

        patient_speech_texts_for_sentiment = [
            seg.get("text","") for seg in final_edited_transcript_segments 
            if seg.get("speaker","").upper() == "PATIENT" and seg.get("text","").strip()
        ]
        sdk_sentiment_results = analyze_sentiment(patient_speech_texts_for_sentiment) if patient_speech_texts_for_sentiment else []
        
        android_sentiment_scores_list = []
        patient_sentiment_idx = 0
        i = 0
        while i < len(final_edited_transcript_segments):
            entry = {"therapist_sentence": None, "therapist_sentence_time": None,
                     "patient_sentence": None, "patient_sentence_time": None,
                     "positive": 0.0, "neutral": 0.0, "negative": 0.0}
            current_seg = final_edited_transcript_segments[i]
            is_therapist = current_seg["speaker"].upper() == "THERAPIST"
            is_patient = current_seg["speaker"].upper() == "PATIENT"

            if is_therapist:
                entry["therapist_sentence"] = current_seg["text"]
                entry["therapist_sentence_time"] = current_seg["timestamp"]
                i += 1
                if i < len(final_edited_transcript_segments) and final_edited_transcript_segments[i]["speaker"].upper() == "PATIENT":
                    patient_seg = final_edited_transcript_segments[i]
                    entry["patient_sentence"] = patient_seg["text"]
                    entry["patient_sentence_time"] = patient_seg["timestamp"]
                    if patient_seg["text"].strip() and patient_sentiment_idx < len(sdk_sentiment_results):
                        score = sdk_sentiment_results[patient_sentiment_idx]
                        entry["positive"], entry["neutral"], entry["negative"] = round(score.positive,3), round(score.neutral,3), round(score.negative,3)
                        patient_sentiment_idx += 1
                    i += 1
            elif is_patient:
                entry["patient_sentence"] = current_seg["text"]
                entry["patient_sentence_time"] = current_seg["timestamp"]
                if current_seg["text"].strip() and patient_sentiment_idx < len(sdk_sentiment_results):
                    score = sdk_sentiment_results[patient_sentiment_idx]
                    entry["positive"], entry["neutral"], entry["negative"] = round(score.positive,3), round(score.neutral,3), round(score.negative,3)
                    patient_sentiment_idx += 1
                i += 1
            else: i += 1; continue 
            
            if entry["therapist_sentence"] or entry["patient_sentence"]:
                android_sentiment_scores_list.append(entry)

        overall_pos, overall_neu, overall_neg = 0.0, 1.0, 0.0
        if sdk_sentiment_results:
            num_analyzed = len(sdk_sentiment_results)
            overall_pos = round(sum(s.positive for s in sdk_sentiment_results) / num_analyzed, 3)
            overall_neu = round(sum(s.neutral for s in sdk_sentiment_results) / num_analyzed, 3)
            overall_neg = round(sum(s.negative for s in sdk_sentiment_results) / num_analyzed, 3)
            total_sent = overall_pos + overall_neu + overall_neg
            if total_sent > 0 and abs(total_sent - 1.0) > 0.01:
                overall_pos = round(overall_pos / total_sent, 3)
                overall_neu = round(overall_neu / total_sent, 3)
                overall_neg = round(1.0 - overall_pos - overall_neu, 3)
        
        patient_full_doc = users_container.read_item(item=processing_item["patient_id"], partition_key=processing_item["patient_id"])
        therapist_full_doc = users_container.read_item(item=therapist_id_pk, partition_key=therapist_id_pk)

        final_details_doc = {
            "id": processing_id, "sessionId": processing_id,
            "therapist_id": therapist_id_pk, "therapist_name": therapist_full_doc.get("userFullName"), "therapist_email": therapist_full_doc.get("email"),
            "patient_id": processing_item["patient_id"], "patient_name": patient_full_doc.get("userFullName"), "patient_email": patient_full_doc.get("email"),
            "patient_date_of_birth": patient_full_doc.get("dateOfBirth"), "treatment_date": processing_item.get("session_date"),
            "summary": processing_item.get("summary_final_edit", processing_item.get("summary_initial","")),
            "timed_notes": processing_item.get("timedNotes_final_edit", processing_item.get("timedNotes_initial", [])),
            "generalNotes": processing_item.get("generalNotes_final_edit", processing_item.get("generalNotes_initial", [])),
            "positive": overall_pos, "neutral": overall_neu, "negative": overall_neg,
            "sentiment_scores": android_sentiment_scores_list,
            "finalized_at_timestamp": datetime.now(timezone.utc).isoformat()
        }
        session_details_container.upsert_item(body=final_details_doc)
        logger.info(f"[FINALIZE TASK] Final session details stored for {processing_id}")

        header_item = session_headers_container.read_item(item=processing_id, partition_key=therapist_id_pk)
        header_item["status"] = "FINALIZED"
        header_item["overall_sentiment_positive"], header_item["overall_sentiment_neutral"], header_item["overall_sentiment_negative"] = overall_pos, overall_neu, overall_neg
        header_item["summary_preview"] = final_details_doc["summary"][:150] 
        header_item["last_updated_at"] = final_details_doc["finalized_at_timestamp"]
        header_item["finalized_session_details_id"] = processing_id
        session_headers_container.replace_item(item=header_item["id"], body=header_item)
        logger.info(f"[FINALIZE TASK] Session header updated to FINALIZED for {processing_id}")

        # Archive or delete processing_item
        processing_item["status"] = "ARCHIVED_FINALIZED"
        processing_item["archived_at"] = datetime.now(timezone.utc).isoformat()
        # Remove potentially large/sensitive fields no longer needed in the archived record
        processing_item.pop("final_transcript_edited_payload", None) 
        session_processing_data_container.replace_item(item=processing_item["id"], body=processing_item)
        logger.info(f"[FINALIZE TASK] Processing item {processing_id} archived.")
        
        return {"status": "SUCCESS", "processing_id": processing_id, "message": "Session finalized."}

    except Exception as e: # Broader exception handling
        logger.error(f"[FINALIZE TASK {self.request.id} ERROR] Finalization failed for {processing_id}: {e}", exc_info=True)
        therapist_id_pk_err_val = processing_id # Default if processing_item couldn't be read
        if 'therapist_id_pk' in locals() and therapist_id_pk: therapist_id_pk_err_val = therapist_id_pk
        
        try: # Try to mark header as failed
            header_err = session_headers_container.read_item(item=processing_id, partition_key=therapist_id_pk_err_val)
            if header_err.get("status") != "FINALIZED":
                header_err["status"] = "FAILED_FINALIZATION"
                session_headers_container.replace_item(item=header_err["id"], body=header_err)
        except Exception as db_e_h: logger.error(f"[FINALIZE TASK DB_ERROR] Could not update header to FAILED for {processing_id}: {db_e_h}")
        
        try: # Try to mark processing_item as failed if not already archived
            proc_item_fail = session_processing_data_container.read_item(item=processing_id, partition_key=processing_id)
            if proc_item_fail.get("status") not in ["ARCHIVED_FINALIZED", "DELETED_AFTER_FINALIZATION"]:
                proc_item_fail["status"] = "FAILED_FINALIZATION"
                proc_item_fail["error_message_finalization"] = str(e)[:1000]
                session_processing_data_container.replace_item(item=proc_item_fail["id"], body=proc_item_fail)
        except cosmos_exceptions.CosmosResourceNotFoundError: pass # Already archived/deleted
        except Exception as db_e_p: logger.error(f"[FINALIZE TASK DB_ERROR] Could not update processing_item to FAILED for {processing_id}: {db_e_p}")
        raise


def structure_dialogue_turns_with_initial_sentiment(flat_transcript_segments, initial_patient_sentiments):
    """
    Transforms a flat list of transcript segments into dialogue turns.
    Initial patient sentiments are matched to patient utterances.
    Output: List of objects similar to SentimentScoreEntry for editing.
    """
    dialogue_turns = []
    patient_sentiment_idx = 0
    i = 0
    while i < len(flat_transcript_segments):
        turn_entry = {
            "therapist_sentence": None, "therapist_sentence_time": None,
            "patient_sentence": None, "patient_sentence_time": None,
            "positive": 0.0, "neutral": 1.0, "negative": 0.0 # Default sentiment
        }
        current_segment = flat_transcript_segments[i]
        is_therapist = current_segment["speaker"].upper() == "THERAPIST"
        is_patient = current_segment["speaker"].upper() == "PATIENT"

        if is_therapist:
            turn_entry["therapist_sentence"] = current_segment["text"]
            turn_entry["therapist_sentence_time"] = current_segment["timestamp"]
            i += 1
            # Check if next is patient for the same "turn"
            if i < len(flat_transcript_segments) and flat_transcript_segments[i]["speaker"].upper() == "PATIENT":
                patient_segment = flat_transcript_segments[i]
                turn_entry["patient_sentence"] = patient_segment["text"]
                turn_entry["patient_sentence_time"] = patient_segment["timestamp"]
                if patient_segment["text"].strip() and patient_sentiment_idx < len(initial_patient_sentiments):
                    score = initial_patient_sentiments[patient_sentiment_idx]
                    turn_entry["positive"] = round(score.positive, 3)
                    turn_entry["neutral"] = round(score.neutral, 3)
                    turn_entry["negative"] = round(score.negative, 3)
                    patient_sentiment_idx += 1
                i += 1
        elif is_patient:
            turn_entry["patient_sentence"] = current_segment["text"]
            turn_entry["patient_sentence_time"] = current_segment["timestamp"]
            if current_segment["text"].strip() and patient_sentiment_idx < len(initial_patient_sentiments):
                score = initial_patient_sentiments[patient_sentiment_idx]
                turn_entry["positive"] = round(score.positive, 3)
                turn_entry["neutral"] = round(score.neutral, 3)
                turn_entry["negative"] = round(score.negative, 3)
                patient_sentiment_idx += 1
            i += 1
        else: # Unknown speaker or structure
            logger.warning(f"Unknown speaker '{current_segment['speaker']}' in STT output.")
            i += 1
            continue 
        
        if turn_entry["therapist_sentence"] or turn_entry["patient_sentence"]:
            dialogue_turns.append(turn_entry)
            
    return dialogue_turns



@celery.task(bind=True, max_retries=3, default_retry_delay=60, acks_late=True, time_limit=600)
def upload_to_blob_and_initiate_processing_task(self, session_id: str, temp_local_audio_path: str, original_filename: str, metadata_json_string: str, therapist_id_for_header_pk: str):
    task_id = self.request.id or "UPLOAD_TASK_UNKNOWN"
    logger.info(f"[UPLOAD TASK {task_id}] Starting for session_id: {session_id}, local_path: {temp_local_audio_path}")
    
    blob_client_for_upload = None # To ensure it's defined for finally block if blob upload fails early
    
    try:
        metadata = json.loads(metadata_json_string) # Parse metadata again

        # 1. Upload to Azure Blob Storage
        blob_service_client_task = BlobServiceClient.from_connection_string(config.AZURE_STORAGE_CONNECTION_STRING)
        blob_folder = session_id
        blob_name_in_storage = f"{blob_folder}/{original_filename}"
        
        blob_client_for_upload = blob_service_client_task.get_blob_client(
            container=config.AUDIO_UPLOAD_BLOB_CONTAINER_NAME, 
            blob=blob_name_in_storage
        )
        with open(temp_local_audio_path, "rb") as audio_data_stream:
            blob_client_for_upload.upload_blob(audio_data_stream, overwrite=True)
        logger.info(f"[UPLOAD TASK {task_id}] Uploaded '{original_filename}' to {blob_client_for_upload.url} for session {session_id}")

        # 2. Create/Update session_processing_data_container document
        # (Most of this logic was in the original /upload route)
        therapist_meta = parse_actor_meta(metadata.get("therapist"), "therapist") # Use the helper
        patient_meta = parse_actor_meta(metadata.get("patient"), "patient")

        session_date_raw_from_client = metadata.get("session_date") # dd-MM-YYYY from client
        session_date_db_fmt = datetime.now(timezone.utc).strftime("%Y-%m-%d") # Default
        
        if session_date_raw_from_client:
            try: 
                # Parse dd-MM-YYYY and format to YYYY-MM-DD for DB
                session_date_db_fmt = datetime.strptime(session_date_raw_from_client, "%d-%m-%Y").strftime("%Y-%m-%d")
            except ValueError: 
                logger.warning(f"[UPLOAD TASK {task_id}] Could not parse session_date '{session_date_raw_from_client}' from metadata. Using current date for DB for session {session_id}.")

        general_notes_list = [] # ... (same parsing as in original /upload) ...
        raw_general_notes = metadata.get("generalNotes", [])
        if isinstance(raw_general_notes, list):
            for note_item in raw_general_notes:
                content = note_item.get("content") if isinstance(note_item, dict) else str(note_item)
                if content is not None: general_notes_list.append(content)
        
        timed_notes_list = [] # ... (same parsing as in original /upload) ...
        raw_timed_notes = metadata.get("timedNotes", [])
        if isinstance(raw_timed_notes, list):
            for tn_item in raw_timed_notes:
                if isinstance(tn_item, dict) and "timestamp" in tn_item and "content" in tn_item:
                    timed_notes_list.append({
                        "timestamp": str(tn_item.get("timestamp","00:00:00")),
                        "content": str(tn_item.get("content",""))
                    })
        
        current_ts_iso = datetime.now(timezone.utc).isoformat()

        processing_doc = {
            "id": session_id, "header_id": session_id, # PK
            "therapist_id": therapist_meta.get("id", therapist_id_for_header_pk), # Ensure therapist_id is consistent 
            "patient_id": patient_meta.get("id"),
            "patient_name": patient_meta.get("name"), 
            "session_date": session_date_db_fmt,
            "original_filename": original_filename, 
            "blob_storage_path": blob_client_for_upload.url,
            "blob_container_name": config.AUDIO_UPLOAD_BLOB_CONTAINER_NAME, 
            "blob_name": blob_name_in_storage,
            "status": "QUEUED_FOR_CELERY_STT", 
            "uploaded_at": current_ts_iso, # This is more like "blob_upload_completed_at"
            "task_upload_id": task_id,
            "summary_initial": metadata.get("summary", ""),
            "generalNotes_initial": general_notes_list, 
            "timedNotes_initial": timed_notes_list,
            "transcript_processed": [], 
            "therapist_speech_stt": "", "patient_speech_stt": "",
        }
        session_processing_data_container.upsert_item(body=processing_doc)
        logger.info(f"[UPLOAD TASK {task_id}] Processing data for session {session_id} stored.")

        # 3. Update session_headers_container status
        try:
            header_item = session_headers_container.read_item(item=session_id, partition_key=therapist_id_for_header_pk)
            header_item["status"] = "QUEUED_FOR_CELERY_STT" # Same as processing_doc
            header_item["last_updated_at"] = current_ts_iso
            session_headers_container.replace_item(item=header_item["id"], body=header_item)
            logger.info(f"[UPLOAD TASK {task_id}] Header for session {session_id} updated to QUEUED_FOR_CELERY_STT.")
        except Exception as e_h_update:
            logger.error(f"[UPLOAD TASK {task_id}] Error updating header {session_id} (PK {therapist_id_for_header_pk}) after blob upload: {e_h_update}", exc_info=True)
            # Continue to dispatch STT task, but log this issue.

        # 4. Dispatch the STT task
        process_audio_stt_task.delay(processing_id=session_id)
        logger.info(f"[UPLOAD TASK {task_id}] Dispatched STT task for session {session_id}.")

        return {"status": "SUCCESS", "session_id": session_id, "message": "Blob uploaded and STT initiated."}

    except Exception as e:
        logger.error(f"[UPLOAD TASK {task_id} ERROR] Failed for session {session_id}: {e}", exc_info=True)
        # Update header to reflect failure if possible
        try:
            header_fail_item = session_headers_container.read_item(item=session_id, partition_key=therapist_id_for_header_pk)
            header_fail_item["status"] = "UPLOAD_FAILED_BLOB_OR_INIT" # More specific error status
            header_fail_item["last_updated_at"] = datetime.now(timezone.utc).isoformat()
            session_headers_container.replace_item(item=header_fail_item["id"], body=header_fail_item)
        except Exception as e_db_fail:
            logger.error(f"[UPLOAD TASK {task_id} DB_ERROR] Could not update header to UPLOAD_FAILED for {session_id}: {e_db_fail}")
        raise # Re-raise for Celery retry
    finally:
        # Clean up the temporary local file from the server
        if temp_local_audio_path and os.path.exists(temp_local_audio_path):
            try:
                os.remove(temp_local_audio_path)
                logger.info(f"[UPLOAD TASK {task_id}] Cleaned up temp server file: {temp_local_audio_path}")
            except Exception as e_clean:
                logger.error(f"[UPLOAD TASK {task_id}] Error cleaning up temp server file {temp_local_audio_path}: {e_clean}")

def parse_actor_meta(actor_str_or_dict, actor_type_name): # Helper for task
    if isinstance(actor_str_or_dict, str):
        try: return json.loads(actor_str_or_dict)
        except json.JSONDecodeError: logger.warning(f"Could not parse JSON string for {actor_type_name} metadata in task: {actor_str_or_dict}"); return {}
    elif isinstance(actor_str_or_dict, dict): return actor_str_or_dict
    logger.warning(f"Unexpected type for {actor_type_name} metadata in task: {type(actor_str_or_dict)}"); return {}

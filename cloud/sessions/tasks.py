# sessions/tasks.py
import os
import tempfile
import time
import json
from datetime import datetime, timedelta, timezone
import uuid
from urllib.parse import urlparse
import logging


from celery import shared_task # Use shared_task or import 'celery' from celery_app.py
# from celery_app import celery # Alternative if you prefer explicit app instance

from azure.storage.blob import BlobServiceClient
from azure.cognitiveservices.speech import (
    SpeechConfig, AudioConfig, ServicePropertyChannel, OutputFormat
)
from azure.cognitiveservices.speech.transcription import ConversationTranscriber
import azure.cognitiveservices.speech as speechsdk
from pydub import AudioSegment

from database.cosmos import ( 
    session_processing_data_container, 
    session_headers_container, 
    session_details_container,
    devices_container, get_user_by_id, 
    users_container 
)

from sessions.utils import analyze_sentiment, create_sentiment_chart
from notifications.fcm import send_fcm_notification
import config 

logger = logging.getLogger(__name__)

def format_timestamp_from_ticks(ticks: int) -> str:
    """Converts 100-nanosecond ticks to HH:MM:SS.mmm string."""
    if ticks is None: return "0:00:00.000"
    seconds = ticks / 10_000_000.0
    return str(timedelta(seconds=round(seconds, 3)))


def get_speech_service_config():
    speech_cfg = SpeechConfig(subscription=config.SPEECH_KEY, region=config.SPEECH_REGION)
    speech_cfg.speech_recognition_language = config.SPEECH_RECOGNITION_LANGUAGE

    # Request detailed output format for word-level timestamps
    speech_cfg.output_format = OutputFormat.Detailed
    speech_cfg.request_word_level_timestamps()

    if config.SPEECH_DIARIZATION_ENABLED:
        speech_cfg.set_service_property(name="speechServiceConnection.diarizationEnabled", value="True", channel=ServicePropertyChannel.UriQueryParameter)
        speech_cfg.set_service_property(name="speechServiceConnection.audioChannelCount", value=config.SPEECH_AUDIO_CHANNEL_COUNT, channel=ServicePropertyChannel.UriQueryParameter)
        speech_cfg.set_service_property(name="speechServiceConnection.enableSeparateRecognitionPerChannel", value="True" if config.SPEECH_SEPARATE_RECOGNITION_PER_CHANNEL else "False", channel=ServicePropertyChannel.UriQueryParameter)
    return speech_cfg


# @celery.task(bind=True, max_retries=3, default_retry_delay=60)
@shared_task(bind=True, max_retries=3, default_retry_delay=60 * 2, acks_late=True)
def process_audio_stt_task(self, processing_id: str):
    logger.info(f"[STT TASK {self.request.id}] Starting for Processing ID: {processing_id}")
    temp_wav_path = None
    temp_download_path = None

    try:
        processing_item = session_processing_data_container.read_item(item=processing_id, partition_key=processing_id)
        therapist_id_for_header_pk = processing_item["therapist_id"]

        processing_item["status"] = "PROCESSING_STT"
        session_processing_data_container.replace_item(item=processing_item["id"], body=processing_item)
        
        try:
            header_item = session_headers_container.read_item(item=processing_id, partition_key=therapist_id_for_header_pk)
            header_item["status"] = "PROCESSING_STT"
            header_item["last_updated_at"] = datetime.now(timezone.utc).isoformat() # Use timezone.utc
            session_headers_container.replace_item(item=header_item["id"], body=header_item)
        except Exception as e_h:
            logger.error(f"Error updating header for {processing_id} during STT start: {e_h}", exc_info=True)
            # Continue with STT processing even if header update fails initially

        # 1. Download audio & Convert
        logger.info(f"[STT TASK {self.request.id}] Downloading audio for {processing_id}")
        blob_service_client_task = BlobServiceClient.from_connection_string(config.AZURE_STORAGE_CONNECTION_STRING)
        # Use stored blob container and name from processing_item if available and preferred
        blob_container = processing_item.get("blob_container_name", config.AUDIO_UPLOAD_BLOB_CONTAINER_NAME)
        blob_name = processing_item.get("blob_name")
        if not blob_name: # Fallback to parsing URL if blob_name not stored
            parsed_url = urlparse(processing_item.get("blob_storage_path",""))
            path_segments = parsed_url.path.strip('/').split('/')
            if len(path_segments) > 1: blob_name = "/".join(path_segments[1:])
            else: raise ValueError("Could not determine blob name from processing item.")

        blob_client = blob_service_client_task.get_blob_client(container=blob_container, blob=blob_name)
        with tempfile.NamedTemporaryFile(suffix=".download", delete=False) as tmp_dl_file:
            temp_download_path = tmp_dl_file.name
            download_stream = blob_client.download_blob()
            tmp_dl_file.write(download_stream.readall())

        temp_wav_path = temp_download_path + ".wav"
        audio_segment = AudioSegment.from_file(temp_download_path)
        audio_segment = audio_segment.set_channels(int(config.SPEECH_AUDIO_CHANNEL_COUNT)).set_frame_rate(16000).set_sample_width(2)
        audio_segment.export(temp_wav_path, format="wav")
        logger.info(f"[STT TASK {self.request.id}] Audio converted to WAV: {temp_wav_path}")

        # 2. Perform Speech-to-Text and Diarization
        logger.info(f"[STT TASK {self.request.id}] Starting STT and Diarization service call.")
        speech_sdk_config = get_speech_service_config()
        audio_input_config = AudioConfig(filename=temp_wav_path)
        transcriber = ConversationTranscriber(speech_config=speech_sdk_config, audio_config=audio_input_config)

        all_recognized_speech_results = [] # Store full result objects
        stt_done = False

        def transcribed_handler(evt: speechsdk.SpeechRecognitionEventArgs):
            logger.debug(f"[STT CB] Reason: {evt.result.reason}, Text: {evt.result.text}, SpeakerId: {evt.result.speaker_id if hasattr(evt.result, 'speaker_id') else 'N/A'}")
            if evt.result.reason == speechsdk.ResultReason.RecognizedSpeech:
                all_recognized_speech_results.append(evt.result) # Store the whole result object

        def session_stopped_handler(evt: speechsdk.SessionEventArgs): nonlocal stt_done; logger.info(f"[STT CB {self.request.id}] Session stopped."); stt_done = True
        def canceled_handler(evt: speechsdk.SpeechRecognitionCanceledEventArgs):
            nonlocal stt_done; logger.warning(f"[STT CB {self.request.id} CANCELED] Reason={evt.reason}")
            if evt.reason == speechsdk.CancellationReason.Error: logger.error(f"[STT CB {self.request.id} CANCELED ErrorDetails]={evt.error_details}")
            stt_done = True
        
        transcriber.transcribed.connect(transcribed_handler)
        transcriber.session_stopped.connect(session_stopped_handler)
        transcriber.canceled.connect(canceled_handler)

        transcriber.start_transcribing_async().get()
        logger.info(f"[STT TASK {self.request.id}] Transcription started, waiting for completion...")
        while not stt_done: time.sleep(0.5)
        transcriber.stop_transcribing_async().get() # Ensure it's awaited
        logger.info(f"[STT TASK {self.request.id}] STT and Diarization service call completed. Received {len(all_recognized_speech_results)} recognized segments.")

        # Process results to get sentence-level timings
        api_transcript_for_db = []
        current_speaker_id_raw = None
        current_speaker_role = "AI_NOTE"
        sentence_buffer = []
        sentence_start_ticks = None
        
        speaker_map_internal = {} # Heuristic for speaker mapping
        # Populate speaker_map_internal (same heuristic as before)
        raw_speaker_ids_from_results = []
        for res in all_recognized_speech_results:
            json_result_str = res.properties.get(speechsdk.PropertyId.SpeechServiceResponse_JsonResult)
            if json_result_str:
                detailed_result = json.loads(json_result_str)
                if detailed_result.get("RecognitionStatus") == "Success" and res.speaker_id:
                    raw_speaker_ids_from_results.append(res.speaker_id)
        
        distinct_raw_speakers = sorted(list(set(raw_speaker_ids_from_results)))
        if len(distinct_raw_speakers) >= 2:
            speaker_map_internal[distinct_raw_speakers[0]] = "Therapist"
            speaker_map_internal[distinct_raw_speakers[1]] = "Patient"
        elif len(distinct_raw_speakers) == 1:
            speaker_map_internal[distinct_raw_speakers[0]] = "Patient"

        # Iterate through all words from all recognized segments
        full_therapist_speech_parts = []
        full_patient_speech_parts = []

        for res_idx, result_obj in enumerate(all_recognized_speech_results):
            json_result_str = result_obj.properties.get(speechsdk.PropertyId.SpeechServiceResponse_JsonResult)
            if not json_result_str: continue

            detailed_result = json.loads(json_result_str)
            if detailed_result.get("RecognitionStatus") != "Success": continue
            
            speaker_id_raw = result_obj.speaker_id if hasattr(result_obj, 'speaker_id') else "UnknownSpeaker"
            assigned_role = speaker_map_internal.get(speaker_id_raw, "AI_NOTE")

            if assigned_role == "Therapist":
                full_therapist_speech_parts.append(detailed_result.get("DisplayText", ""))
            elif assigned_role == "Patient":
                full_patient_speech_parts.append(detailed_result.get("DisplayText", ""))

            words = detailed_result.get("NBest", [{}])[0].get("Words", [])
            if not words: continue

            for word_info in words:
                word_text = word_info.get("Word")
                word_offset_ticks = word_info.get("Offset")
                # word_duration_ticks = word_info.get("Duration")

                if sentence_start_ticks is None:
                    sentence_start_ticks = word_offset_ticks
                sentence_buffer.append(word_text)

                # Simple sentence ending detection (can be improved with NLTK sent_tokenize on larger text blocks)
                if word_text.endswith(('.', '?', '!')):
                    api_transcript_for_db.append({
                        "speaker": assigned_role,
                        "text": " ".join(sentence_buffer),
                        "timestamp": format_timestamp_from_ticks(sentence_start_ticks) # Start time of the sentence
                    })
                    sentence_buffer = []
                    sentence_start_ticks = None
            
            # If there's a remaining buffer for this speaker segment (e.g., no punctuation at end)
            # and it's the last segment or speaker changes, flush it.
            is_last_segment = (res_idx == len(all_recognized_speech_results) - 1)
            next_speaker_id_raw = None
            if not is_last_segment:
                 next_result_obj = all_recognized_speech_results[res_idx+1]
                 next_speaker_id_raw = next_result_obj.speaker_id if hasattr(next_result_obj, 'speaker_id') else "UnknownSpeaker"

            if sentence_buffer and (is_last_segment or speaker_id_raw != next_speaker_id_raw):
                api_transcript_for_db.append({
                    "speaker": assigned_role,
                    "text": " ".join(sentence_buffer),
                    "timestamp": format_timestamp_from_ticks(sentence_start_ticks)
                })
                sentence_buffer = []
                sentence_start_ticks = None
        
        # Ensure any final utterances are captured if the loop finished with a buffer
        if sentence_buffer and sentence_start_ticks is not None:
             # Determine speaker for this last bit if possible (might be tricky without next segment)
             # For simplicity, using the last known assigned_role.
            api_transcript_for_db.append({
                "speaker": assigned_role if 'assigned_role' in locals() else "AI_NOTE", # Get last assigned role
                "text": " ".join(sentence_buffer),
                "timestamp": format_timestamp_from_ticks(sentence_start_ticks)
            })

        therapist_speech_text = " ".join(full_therapist_speech_parts).strip()
        patient_speech_text = " ".join(full_patient_speech_parts).strip()

        # 3. Update session_processing_data_container item
        logger.info(f"[STT TASK {self.request.id}] Updating database with processed transcript for {processing_id}")
        processing_item["transcript_processed"] = api_transcript_for_db # Now with sentence-level timestamps
        processing_item["therapist_speech_stt"] = therapist_speech_text
        processing_item["patient_speech_stt"] = patient_speech_text
        processing_item["status"] = "COMPLETED_PENDING_REVIEW"
        processing_item["stt_processed_at"] = datetime.now(timezone.utc).isoformat()
        session_processing_data_container.replace_item(item=processing_item["id"], body=processing_item)

        # 4. Update session_headers_container item
        try:
            header_item_final = session_headers_container.read_item(item=processing_id, partition_key=therapist_id_for_header_pk)
            header_item_final["status"] = "COMPLETED_PENDING_REVIEW"
            header_item_final["last_updated_at"] = datetime.now(timezone.utc).isoformat()
            session_headers_container.replace_item(item=header_item_final["id"], body=header_item_final)
        except Exception as e_h_final:
            logger.error(f"Error updating header to PENDING_REVIEW for {processing_id}: {e_h_final}", exc_info=True)
            # Non-fatal for the main task flow if header update fails

        # 5. Send FCM Notification
        logger.info(f"[STT TASK {self.request.id}] Sending FCM to therapist {processing_item['therapist_id']}")
        fcm_payload_data = {
            "notification_type": "SESSION_READY", "title": "Session Ready for Review",
            "body": f"The transcript for your session with {processing_item.get('patient_name', 'patient')} is ready.", 
            "dataId": processing_id
        }
        device_query_fcm = "SELECT * FROM c WHERE c.user_id = @uid"
        device_params_fcm = [{"name": "@uid", "value": processing_item["therapist_id"]}]
        therapist_devices_fcm = list(devices_container.query_items(query=device_query_fcm, parameters=device_params_fcm, enable_cross_partition_query=True))
        for device in therapist_devices_fcm:
            token = device.get("token")
            if token: send_fcm_notification(token, fcm_payload_data)
        logger.info(f"[STT TASK {self.request.id}] FCM notification process completed for {processing_id}")
        
        return {"status": "SUCCESS", "processing_id": processing_id, "message": "STT complete with sentence timings, ready for review."}

    except Exception as e:
        logger.error(f"[STT TASK {self.request.id} ERROR] Main processing failed for {processing_id}: {e}", exc_info=True)
        try:
            item_err = session_processing_data_container.read_item(item=processing_id, partition_key=processing_id)
            item_err["status"] = "FAILED_STT_PROCESSING"
            item_err["error_message"] = str(e)
            session_processing_data_container.replace_item(item=item_err["id"], body=item_err)
        except Exception as db_e_final:
            logger.error(f"[STT TASK {self.request.id} DB ERROR] Could not update FAILED status for {processing_id}: {db_e_final}", exc_info=True)
        raise # Re-raise to mark Celery task as FAILED
    finally:
        if temp_download_path and os.path.exists(temp_download_path): os.remove(temp_download_path)
        if temp_wav_path and os.path.exists(temp_wav_path): os.remove(temp_wav_path)
        logger.info(f"[STT TASK {self.request.id}] Cleanup complete for {processing_id}.")

        
@shared_task(bind=True, max_retries=3, default_retry_delay=60)
def finalize_session_task(self, processing_id: str):
    logger.info(f"[CELERY SENTIMENT TASK {self.request.id}] Starting for Processing ID: {processing_id}")
    try:
        try:
            processing_item = session_processing_data_container.read_item(item=processing_id, partition_key=processing_id)
        
            # Get the edited transcript and other necessary data
            final_edited_transcript_segments = processing_item.get("final_transcript_edited_payload", [])
            patient_speech_segments_for_sentiment = [
                seg.get("text","") for seg in final_edited_transcript_segments if seg.get("speaker","").lower()=="patient" and seg.get("text","").strip()
            ]
        except Exception as e:
            logger.error(f"[CELERY SENTIMENT TASK {self.request.id} ERROR] Failed to read processing item {processing_id}: {e}", exc_info=True)
            raise

        try:
            # 1. Perform Sentiment Analysis (logic moved from data/routes.py)
            final_analyzed_sentiment_scores = []
            final_sentiment_chart_b64 = ""
            final_overall_positive, final_overall_neutral, final_overall_negative = 0.0, 0.0, 0.0

            if patient_speech_segments_for_sentiment:
                logger.info(f"[CELERY SENTIMENT TASK {self.request.id}] Analyzing {len(patient_speech_segments_for_sentiment)} patient speech segments.")
                raw_sdk_sentiment_scores = analyze_sentiment(patient_speech_segments_for_sentiment) # From sessions.utils
                for i, text_segment in enumerate(patient_speech_segments_for_sentiment):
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
            #             
            final_details_doc = {
                "id": processing_id, # PK, same as session_id
                "sessionId": processing_id,
                "treatment_date": processing_item.get("session_date"),
                "full_final_therapist_speech": " ".join([s.get("text","") for s in final_edited_transcript_segments if s.get("speaker","").lower()=="therapist"]),
                "full_final_patient_speech": " ".join(patient_speech_segments_for_sentiment),
                "final_edited_transcript_segments": final_edited_transcript_segments,
                "detailed_summary_final": processing_item.get("summary_final_edit", processing_item.get("summary_initial")),
                "detailed_timed_notes_final": processing_item.get("timedNotes_final_edit", processing_item.get("timedNotes_initial")),
                "detailed_general_notes_final": processing_item.get("generalNotes_final_edit", processing_item.get("generalNotes_initial")),
                "final_sentiment_scores_per_segment": final_analyzed_sentiment_scores,
                "overall_positive_final": final_overall_positive, # Calculated sentiment
                "overall_neutral_final": final_overall_neutral,
                "overall_negative_final": final_overall_negative,
                "final_sentiment_chart_base64": final_sentiment_chart_b64,
                "finalized_at_timestamp": datetime.now(timezone.utc).isoformat()
            }
            # Assuming session_details_container is imported from database.cosmos
            session_details_container.upsert_item(body=final_details_doc)
            logger.info(f"[FINALIZE TASK {self.request.id}] Final session details stored for {processing_id}")
        except Exception as e:
            logger.error(f"[CELERY SENTIMENT TASK {self.request.id} ERROR] Final sentiment analysis failed for {processing_id}: {e}", exc_info=True)
            raise

        try:
            # 3. Update the session_headers_container item
            header_item = session_headers_container.read_item(item=processing_id, partition_key=processing_item["therapist_id"]) # Assuming PK for header
            header_item["status"] = "FINALIZED"
            header_item["overall_sentiment_positive"] = final_overall_positive
            header_item["overall_sentiment_neutral"] = final_overall_neutral
            header_item["overall_sentiment_negative"] = final_overall_negative
            header_item["summary_preview"] = final_details_doc["detailed_summary_final"][:150] # Update preview if summary changed
            header_item["last_updated_at"] = datetime.now(timezone.utc).isoformat()
            header_item["finalized_session_details_id"] = processing_id # Link to details
            session_headers_container.replace_item(item=header_item["id"], body=header_item)
            logger.info(f"[FINALIZE TASK {self.request.id}] Session header updated to FINALIZED for {processing_id}")

            # 4. Update/Delete item in session_processing_data_container
            session_processing_data_container.delete_item(item=processing_id, partition_key=processing_id)
            logger.info(f"[FINALIZE TASK {self.request.id}] Processing item {processing_id} archived.")

        except Exception as e_h:
            logger.error(f"Error updating FINALIZED header for {processing_id}: {e_h}")
            raise


    except Exception as e:
        logger.error(f"[CELERY SENTIMENT TASK {self.request.id} ERROR] Final sentiment analysis failed for {processing_id}: {e}", exc_info=True)
        try:
            item_err = session_headers_container.read_item(item=processing_id, partition_key=processing_id)
            item_err["status"] = "FAILED_FINAL_SENTIMENT_ANALYSIS"
            item_err["error_message_sentiment"] = str(e) # Add specific error field
            session_processing_data_container.replace_item(item=item_err["id"], body=item_err)
        except Exception as db_e:
            logger.error(f"[CELERY SENTIMENT TASK {self.request.id} DB ERROR] Could not update FAILED status for {processing_id}: {db_e}", exc_info=True)
        raise # Re-raise to mark task as FAILED in Celery
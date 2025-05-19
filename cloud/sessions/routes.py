# sessions/routes.py
from flask import Blueprint, request, jsonify, current_app
import uuid
import os
import logging
import json
from datetime import datetime, timezone
import socket


from flask_jwt_extended import jwt_required, get_jwt_identity
from database.cosmos import (
    get_user_by_id, get_session_summaries_for_user, search_session_summaries_by_query,
    session_headers_container, session_processing_data_container, session_details_container
)
from azure.cosmos import exceptions as cosmos_exceptions # Import for CosmosResourceNotFoundError
from .tasks import upload_to_blob_and_initiate_processing_task
import config 

from azure.storage.blob import BlobServiceClient
from .tasks import simple_test_task  

sessions_bp = Blueprint("sessions_bp", __name__)
logger = logging.getLogger(__name__)

# Initialize Blob Service Client
try:
    if config.AZURE_STORAGE_CONNECTION_STRING:
        blob_service_client = BlobServiceClient.from_connection_string(config.AZURE_STORAGE_CONNECTION_STRING)
    else:
        blob_service_client = None
        logger.error("Azure Blob Storage connection string not configured. Uploads will fail.")
except Exception as e:
    logger.error(f"FATAL: Could not initialize Azure Blob Storage client: {e}", exc_info=True)
    blob_service_client = None

import tempfile 

TEMP_UPLOAD_DIR = config.TEMP_UPLOAD_DIR
logger.info(f"Using TEMP_UPLOAD_DIR from config: {TEMP_UPLOAD_DIR}")
if not os.path.exists(TEMP_UPLOAD_DIR):
    try:
        os.makedirs(TEMP_UPLOAD_DIR, exist_ok=True)
        logger.info(f"Created TEMP_UPLOAD_DIR: {TEMP_UPLOAD_DIR}")
    except Exception as e_mkdir:
        # Log an error if directory creation fails. This could be a permissions issue.
        logger.error(f"CRITICAL: Could not create TEMP_UPLOAD_DIR {TEMP_UPLOAD_DIR}: {e_mkdir}", exc_info=True)


@sessions_bp.route('/test-socket-to-redis', methods=['GET'])
def test_socket_to_redis():
    host = "redis"
    port = 6379
    connection_message = ""
    try:
        logger.info(f"Attempting Python socket connection to {host}:{port}")
        sock = socket.create_connection((host, port), timeout=5)
        connection_message = f"Successfully connected to {host}:{port} via Python socket."
        logger.info(connection_message)

        # Optional: Try sending a PING command (raw Redis protocol)
        sock.sendall(b"*1\r\n$4\r\nPING\r\n")
        response = sock.recv(1024)
        logger.info(f"Redis PING response: {response}")
        if b"+PONG" in response:
            connection_message += " PING successful."
        else:
            connection_message += f" PING got unexpected response: {response!r}"
        sock.close()
        return jsonify({"status": "success", "message": connection_message}), 200
    except socket.timeout:
        error_message = f"Python socket connection to {host}:{port} timed out."
        logger.error(error_message)
        return jsonify({"status": "error", "message": error_message}), 500
    except ConnectionRefusedError:
        error_message = f"Python socket connection to {host}:{port} was refused."
        logger.error(error_message)
        return jsonify({"status": "error", "message": error_message}), 500
    except socket.gaierror as e: # Address info error (e.g., name not known)
        error_message = f"Python socket GAIError for {host}:{port}: {e}"
        logger.error(error_message)
        return jsonify({"status": "error", "message": error_message}), 500
    except Exception as e:
        error_message = f"Python socket connection to {host}:{port} failed with other error: {e}"
        logger.error(error_message, exc_info=True)
        return jsonify({"status": "error", "message": error_message}), 500

# Your existing /test-celery route (keep it for comparison)
@sessions_bp.route('/test-celery', methods=['GET'])
def test_celery_dispatch():
    try:
        logger.info("Attempting to dispatch simple_test_task...")
        task_result_async = simple_test_task.delay(5, 10)
        logger.info(f"Dispatched simple_test_task. Task ID: {task_result_async.id}")
        return jsonify({"message": "Simple test task dispatched!", "task_id": task_result_async.id}), 200
    except Exception as e:
        logger.error(f"Error dispatching simple_test_task: {e}", exc_info=True)
        return jsonify({"error": "Failed to dispatch simple test task", "details": str(e)}), 500

@sessions_bp.route("/<string:session_id>/details", methods=["GET"])
@jwt_required()
def get_final_session_details(session_id): 
    user_id = get_jwt_identity()
    current_user = get_user_by_id(user_id)
    if not current_user: 
        return jsonify({"error": "Unauthorized"}), 401

    try:
        session_doc = session_details_container.read_item(item=session_id, partition_key=session_id)
    except cosmos_exceptions.CosmosResourceNotFoundError:
        logger.info(f"Final session details {session_id} not found.")
        return jsonify({"error": "Session not found"}), 404
    except Exception as e: 
        logger.error(f"Error fetching session details {session_id}: {e}", exc_info=True)
        return jsonify({"error": "Internal server error"}), 500

    if user_id not in [session_doc.get("patient_id"), session_doc.get("therapist_id")]:
        return jsonify({"error": "Forbidden"}), 403

    treatment_date_db = session_doc.get("treatment_date")
    treatment_date_api = treatment_date_db 
    if treatment_date_db:
        try:
            treatment_date_api_fmt = datetime.strptime(treatment_date_db, "%Y-%m-%d").strftime("%d-%m-%Y")
        except ValueError:
            logger.warning(f"Could not parse treatment_date '{treatment_date_db}' for session {session_id} (details).")

    patient_dob_db = session_doc.get("patient_date_of_birth") # Expected YYYY-MM-DD from DB
    patient_dob_api_fmt = patient_dob_db
    if patient_dob_db:
        try:
            patient_dob_api_fmt = datetime.strptime(patient_dob_db, "%Y-%m-%d").strftime("%d-%m-%Y")
        except ValueError:
            logger.warning(f"Could not parse patient_date_of_birth '{patient_dob_db}' (YYYY-MM-DD expected) for session {session_id} (details). Sending as is.")

    response = {
        "sessionId": session_doc.get("sessionId", session_doc.get("id")), 
        "therapist_name": session_doc.get("therapist_name"),
        "therapist_email": session_doc.get("therapist_email"),
        "patient_id": session_doc.get("patient_id"),
        "patient_name": session_doc.get("patient_name"),
        "patient_email": session_doc.get("patient_email"),
        "patient_date_of_birth": patient_dob_api_fmt, 
        "treatment_date": treatment_date_api_fmt,
        "summary": session_doc.get("summary"), 
        "timed_notes": session_doc.get("timed_notes", []), 
        "generalNotes": session_doc.get("generalNotes", []), 
        "positive": session_doc.get("positive", 0.0), 
        "neutral": session_doc.get("neutral", 0.0), 
        "negative": session_doc.get("negative", 0.0), 
        "sentiment_scores": session_doc.get("sentiment_scores", []), # List<SentimentScoreEntry>
        # No therapist_speech or patient_speech strings as per corrected understanding
    }
    return jsonify(response), 200

# Other routes (/me, /search) remain largely the same as previous correct versions.

@sessions_bp.route("/me", methods=["GET"])
@jwt_required()
def get_my_final_sessions():
    user_id = get_jwt_identity()
    current_user = get_user_by_id(user_id)
    if not current_user: return jsonify({"error": "Unauthorized"}), 401

    user_type = current_user.get("type", "").upper()
    if user_type not in ["PATIENT", "THERAPIST"]:
        return jsonify({"error": "Invalid user type"}), 403 

    try:
        summaries = get_session_summaries_for_user(user_id, user_type) 
        return jsonify(summaries), 200
    except Exception as e:
        logger.error(f"Error in /sessions/me for user {user_id}: {e}", exc_info=True)
        return jsonify({"error": "Internal server error"}), 500


@sessions_bp.route("/search", methods=["GET"])
@jwt_required()
def search_final_sessions():
    user_id = get_jwt_identity()
    current_user = get_user_by_id(user_id)
    if not current_user or current_user.get("type","").upper() != "THERAPIST":
        return jsonify({"error": "Forbidden: Only therapists can search sessions."}), 403

    query_term = request.args.get("query", "").strip()
    if not query_term: return jsonify([]), 200

    try:
        results = search_session_summaries_by_query(user_id, query_term) 
        return jsonify(results), 200
    except Exception as e:
        logger.error(f"Error in /sessions/search (therapist {user_id}, query '{query_term}'): {e}", exc_info=True)
        return jsonify({"error": "Internal server error"}), 500


@sessions_bp.route('/upload', methods=['POST'])
@jwt_required()
def upload_audio_session_to_celery():
    current_user_id = get_jwt_identity()
    user = get_user_by_id(current_user_id) 

    if not user:
        return jsonify({"error": "User not found or unauthorized"}), 401

    audio_file_part = request.files.get("audio_file") 
    if not audio_file_part or not audio_file_part.filename:
        logger.warning("Missing 'audio_file' part or filename in async upload from user %s.", current_user_id)
        return jsonify({"error": "Missing 'audio_file' part or filename in request"}), 400

    metadata_json_string = request.form.get("metadata")
    if not metadata_json_string:
        logger.warning("Missing 'metadata' part in async upload from user %s for file %s.", current_user_id, audio_file_part.filename)
        return jsonify({"error": "Missing 'metadata' part in request"}), 400

    try:
        metadata = json.loads(metadata_json_string)
    except json.JSONDecodeError as e:
        logger.warning("Invalid JSON in metadata from user %s for file %s (async). Error: %s", current_user_id, audio_file_part.filename, e)
        return jsonify({"error": "Invalid JSON in metadata"}), 400
    
    session_id_str = str(uuid.uuid4())
    original_filename = audio_file_part.filename
    
    # --- Save to temporary local file on server ---
    temp_file_path = os.path.join(TEMP_UPLOAD_DIR, f"{session_id_str}_{original_filename}")
    logger.info(f"Attempting to save uploaded file to: {temp_file_path}") # Add this log

    try:
        audio_file_part.save(temp_file_path)
        logger.info(f"Successfully saved incoming audio to {temp_file_path} for session {session_id_str}")
        if os.path.exists(temp_file_path):
            logger.info(f"CONFIRMED from Flask: File {temp_file_path} exists. Size: {os.path.getsize(temp_file_path)}")
        else:
            logger.error(f"CRITICAL from Flask: File {temp_file_path} DOES NOT EXIST after save attempt.")
            return jsonify({"error": "Server error: Failed to save uploaded file persistently."}), 500
    except Exception as e_save:
        logger.error(f"Error saving incoming audio temporarily for session {session_id_str} to {temp_file_path}: {e_save}", exc_info=True)
        return jsonify({"error": "Server error saving uploaded file."}), 500

    # --- Create a minimal session header immediately ---
    # This gives the client an ID and an initial status.
    # The Celery task will update it further.
    try:
        def parse_actor_meta(actor_str_or_dict, actor_type_name): # Helper from previous version
            if isinstance(actor_str_or_dict, str):
                try: return json.loads(actor_str_or_dict)
                except json.JSONDecodeError: logger.warning(f"Could not parse JSON string for {actor_type_name} metadata: {actor_str_or_dict}"); return {}
            elif isinstance(actor_str_or_dict, dict): return actor_str_or_dict
            logger.warning(f"Unexpected type for {actor_type_name} metadata: {type(actor_str_or_dict)}"); return {}

        therapist_details_dict = parse_actor_meta(metadata.get("therapist"), "therapist")
        patient_details_dict = parse_actor_meta(metadata.get("patient"), "patient")

        therapist_id_from_meta = therapist_details_dict.get("id", user.get("id"))
        therapist_name_from_meta = therapist_details_dict.get("name", user.get("userFullName"))
        patient_id_from_meta = patient_details_dict.get("id")
        patient_name_from_meta = patient_details_dict.get("name")

        if not patient_id_from_meta or not patient_name_from_meta:
            logger.error(f"Missing patient ID or name in metadata for session {session_id_str} by user {current_user_id} (async). Metadata: {metadata}")
            # Clean up temp file before returning error
            if os.path.exists(temp_file_path): os.remove(temp_file_path)
            return jsonify({"error": "Patient ID and Name are required in metadata"}), 400

        session_date_raw_from_client = metadata.get("session_date") # Expected dd-MM-YYYY from client
        session_date_db_fmt = datetime.now(timezone.utc).strftime("%Y-%m-%d") # Default to YYYY-MM-DD

        if session_date_raw_from_client:
            try: session_date_db = datetime.strptime(session_date_raw_from_client, "%d-%m-%Y")
            except ValueError: logger.warning(f"Could not parse session_date '{session_date_raw_from_client}' for session {session_id_str} (async). Storing as is.")
        else: session_date_db = datetime.now(timezone.utc).strftime("%d-%m-%Y")

        current_ts_iso = datetime.now(timezone.utc).isoformat()
        header_doc = {
            "id": session_id_str, "sessionId": session_id_str,
            "therapist_id": therapist_id_from_meta, 
            "therapist_name": therapist_name_from_meta, 
            "patient_id": patient_id_from_meta, 
            "patient_name": patient_name_from_meta,
            "treatment_date": session_date_db_fmt, 
            "title": f"Session: {patient_name_from_meta} - {session_date_raw_from_client or session_date_db}",
            "status": "UPLOAD_REQUESTED", # New initial status
            "summary_preview": metadata.get("summary", "")[:150], 
            "uploaded_at": current_ts_iso, 
            "last_updated_at": current_ts_iso,
            "processing_id_link": session_id_str, # Will be same as id
             # Initialize sentiment to avoid issues if task fails before setting them
            "overall_sentiment_positive": 0.0, 
            "overall_sentiment_neutral": 1.0, 
            "overall_sentiment_negative": 0.0,
        }
        # PK for session_headers_container is therapist_id
        session_headers_container.upsert_item(body=header_doc)
        logger.info(f"Initial header created for session {session_id_str} by user {current_user_id}. Status: UPLOAD_REQUESTED.")

    except Exception as e_db:
        logger.error(f"Error creating initial session header for {session_id_str} (async): {e_db}", exc_info=True)
        if os.path.exists(temp_file_path): os.remove(temp_file_path) # Cleanup temp file
        return jsonify({"error": "Server error during initial processing."}), 500

    # --- Dispatch Celery task to handle blob upload and further processing ---
    try:
        upload_to_blob_and_initiate_processing_task.delay(
            session_id=session_id_str,
            temp_local_audio_path=temp_file_path,
            original_filename=original_filename,
            metadata_json_string=metadata_json_string, # Pass full metadata string
            therapist_id_for_header_pk=therapist_id_from_meta # For header updates
        )
        logger.info(f"Dispatched 'upload_to_blob_and_initiate_processing_task' for session {session_id_str}")
    except Exception as e_celery:
        logger.error(f"Error dispatching Celery task for session {session_id_str} (async): {e_celery}", exc_info=True)
        # Critical error. Status in header is UPLOAD_REQUESTED but task not dispatched.
        # Might need a cleanup job or manual intervention for such cases.
        # For now, try to update header to reflect failure.
        try:
            header_doc["status"] = "UPLOAD_FAILED_TASK_DISPATCH"
            header_doc["last_updated_at"] = datetime.now(timezone.utc).isoformat()
            session_headers_container.replace_item(item=header_doc["id"], body=header_doc)
        except Exception: pass # Best effort
        if os.path.exists(temp_file_path): os.remove(temp_file_path)
        return jsonify({"error": "Server error queueing file for processing."}), 500

    return jsonify({
        "session_id": session_id_str, 
        "status": "UPLOAD_ACCEPTED_FOR_PROCESSING", 
        "message": "Audio received and queued for background processing."
    }), 202 # HTTP 202 Accepted
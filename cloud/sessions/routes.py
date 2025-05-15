# sessions/routes.py
from flask import Blueprint, request, jsonify, current_app
from azure.cognitiveservices.speech import AudioConfig, PropertyId, ServicePropertyChannel
import azure.cognitiveservices.speech as speechsdk
import uuid
import os
import time
import tempfile
import subprocess
from azure.cosmos.exceptions import CosmosResourceNotFoundError
from tempfile import NamedTemporaryFile
from pydub import AudioSegment
from notifications.fcm import send_fcm_notification
import uuid, os, time, base64
from io import BytesIO
import matplotlib.pyplot as plt
import numpy as np
from sessions.utils import analyze_sentiment, create_sentiment_chart
from flask_jwt_extended import jwt_required, get_jwt_identity
from database.cosmos import (
    get_user_by_id, get_session_summaries_for_user, search_session_summaries_by_query,
    session_headers_container, session_processing_data_container, session_details_container, 
)
import config

from datetime import datetime
import json
from notifications.fcm import send_fcm_notification
from datetime import timedelta

from azure.storage.blob import BlobServiceClient
from .tasks import process_audio_stt_task




sessions_bp = Blueprint("sessions_bp", __name__)

try:
    blob_service_client = BlobServiceClient.from_connection_string(config.AZURE_STORAGE_CONNECTION_STRING)
except Exception as e:
    current_app.logger.error(f"FATAL: Could not initialize Azure Blob Storage client: {e}")
    blob_service_client = None


@sessions_bp.route("/<string:session_id>/details", methods=["GET"])
@jwt_required()
def get_final_session_details(session_id): # Renamed for clarity
    user_id = get_jwt_identity()
    current_user = get_user_by_id(user_id)
    if not current_user: return jsonify({"error": "Unauthorized"}), 401

    try:
        # Query 'sessions_container' using the session_id (which is 'id' in the container)
        # Assuming 'id' is the partition key for sessions_container
        session_doc = session_details_container.read_item(item=session_id, partition_key=session_id)
    except CosmosResourceNotFoundError:
        current_app.logger.info(f"Final session {session_id} not found for user {user_id}.")
        return jsonify({"error": "Session not found"}), 404
    except Exception as e: # Catch other potential errors during DB read
        current_app.logger.error(f"Error fetching session {session_id} for user {user_id}: {e}", exc_info=True)
        return jsonify({"error": "Internal server error"}), 500

    # Authorization: Only the patient or therapist involved can access
    if user_id not in [session_doc.get("patient_id"), session_doc.get("therapist_id")]:
        current_app.logger.warning(f"Forbidden attempt by user {user_id} to access session {session_id}.")
        return jsonify({"error": "Forbidden"}), 403

    # Construct response based on API Spec FinalSessionDetailResponse.java (pg. 9)
    # The 'session_doc' from 'sessions_container' should now have all these fields.
    response = {
        "sessionId": session_doc.get("sessionId", session_doc.get("id")), # From API spec
        "therapist_name": session_doc.get("therapist_name"),
        "therapist_email": session_doc.get("therapist_email"),
        "patient_id": session_doc.get("patient_id"),
        "patient_name": session_doc.get("patient_name"),
        "patient_email": session_doc.get("patient_email"),
        "patient_date_of_birth": session_doc.get("patient_date_of_birth"),
        "treatment_date": session_doc.get("treatment_date"),
        "therapist_speech": session_doc.get("therapist_speech"), # Final version
        "patient_speech": session_doc.get("patient_speech"),   # Final version
        "summary": session_doc.get("summary"),
        "timed_notes": session_doc.get("timed_notes", []),
        "generalNotes": session_doc.get("generalNotes", []), # API spec: "generalNotes"
        "positive": session_doc.get("positive", 0.0),
        "neutral": session_doc.get("neutral", 0.0),
        "negative": session_doc.get("negative", 0.0),
        "sentiment_scores": session_doc.get("sentiment_scores", []), # List of {sentence, positive, neutral, negative}
        # The API spec's sentiment_scores is more complex (therapist_sentence, patient_sentence etc.)
        # The current `final_analyzed_sentiment_scores` is simpler. Adjust if strict adherence is needed.
        # "final_transcript": session_doc.get("final_transcript_for_display") # If you stored this for easy display
    }
    return jsonify(response), 200



@sessions_bp.route("/me", methods=["GET"])
def get_my_final_sessions(): # Renamed for clarity
    user_id = get_jwt_identity()
    current_user = get_user_by_id(user_id)
    if not current_user: return jsonify({"error": "Unauthorized"}), 401

    user_type = current_user.get("type", "").lower() # patient | therapist
    if user_type not in ["patient", "therapist"]:
        current_app.logger.warning(f"User {user_id} with invalid type '{user_type}' tried to access /sessions/me.")
        return jsonify([]), 200 # Or an error


    query = f"SELECT * FROM c WHERE c.patient_id = @user_id ORDER BY c.treatment_date DESC" # Example ordering
    params = [{"name": "@user_id", "value": user_id}]

    try:
        summaries = get_session_summaries_for_user(user_id, user_type) 
        return jsonify(summaries), 200
    except Exception as e:
        current_app.logger.error(f"Error in /sessions/me for user {user_id}: {e}", exc_info=True)
        return jsonify({"error": "Internal server error"}), 500


@sessions_bp.route("/search", methods=["GET"]) # API Spec pg. 8
@jwt_required()
def search_final_sessions(): # Renamed for clarity
    user_id = get_jwt_identity() # Therapist ID
    current_user = get_user_by_id(user_id)
    if not current_user or current_user.get("type","").lower() != "therapist":
        return jsonify({"error": "Forbidden: Only therapists can search sessions."}), 403

    query_term = request.args.get("query", "").strip()
    if not query_term: return jsonify([]), 200

    try:
        results = search_session_summaries_by_query(user_id, query_term) 
        return jsonify(results), 200
    except Exception as e:
        current_app.logger.error(f"Error in /sessions/search for user {user_id} with query '{query_term}': {e}", exc_info=True)
        return jsonify({"error": "Internal server error"}), 500




@sessions_bp.route('/upload', methods=['POST'])
@jwt_required()
def upload_audio_session_to_celery():
    current_user_id = get_jwt_identity()
    user = get_user_by_id(current_user_id) # Validate user

    if not user:
        return jsonify({"error": "User not found or unauthorized"}), 401

    if not blob_service_client:
        current_app.logger.error("Azure Blob service not initialized. Upload failed.")
        return jsonify({"error": "Server configuration error, cannot process upload."}), 503
    
    audio_file = request.files.get("file") # Corrected: API spec uses "file" as the part name
    metadata_json_string = request.form.get("metadata")

    if not audio_file or not metadata_json_string:
        current_app.logger.error("Missing audio file or metadata in /upload request.")
        return jsonify({"error": "Missing audio file or metadata"}), 400


    try:
        # metadata is the parsed JSON from the metadata_json_string
        metadata = json.loads(metadata_json_string)
    except json.JSONDecodeError:
        current_app.logger.error("Invalid JSON in metadata for /upload request.")
        return jsonify({"error": "Invalid JSON in metadata"}), 400

    try:
        shared_id = str(uuid.uuid4())
        original_filename = audio_file.filename
        blob_folder = f"{shared_id}"; blob_name = f"{blob_folder}/{original_filename}"
        blob_client = blob_service_client.get_blob_client(container=config.AUDIO_UPLOAD_BLOB_CONTAINER_NAME, blob=blob_name)
        audio_file.seek(0); blob_client.upload_blob(audio_file.stream, overwrite=True)
        current_app.logger.info(f"Audio file {original_filename} uploaded to {blob_client.url} for proc ID {shared_id}")

        header_doc = {
            "id": shared_id, # PK, same as session ID
            "sessionId": shared_id,
            "therapist_id": metadata["therapist"]["id"],
            "therapist_name": metadata["therapist"].get("name"), # From client metadata
            "patient_id": metadata["patient"]["id"],
            "patient_name": metadata["patient"].get("name"),
            "treatment_date": metadata.get("session_date"),
            "status": "PROCESSING_STT", # Initial status for header
            "summary_preview": metadata.get("summary", "")[:150], # Max 150 chars
            "overall_sentiment_positive": 0.0, # Initialize
            "overall_sentiment_neutral": 1.0, # Default to neutral
            "overall_sentiment_negative": 0.0,
            "processing_id_link": shared_id, # Link to item in session_processing_data_container
            "uploaded_at": datetime.utcnow().isoformat(),
            "last_updated_at": datetime.utcnow().isoformat()
        }

        session_headers_container.create_item(body=header_doc)
        current_app.logger.info(f"Session header created for ID: {shared_id}")

        processing_doc = {
            "id": shared_id, # PK, same as session ID
            "header_id": shared_id, # Link back to header
            "therapist_id": metadata["therapist"]["id"], # For task routing/auth if needed
            "patient_id": metadata["patient"]["id"],
            "patient_name": metadata["patient"].get("name"), # For FCM
            "session_date": metadata.get("session_date"),
            "original_filename": original_filename,
            "blob_storage_path": blob_client.url,
            "blob_container_name": config.AUDIO_UPLOAD_BLOB_CONTAINER_NAME,
            "blob_name": blob_name,
            "status": "QUEUED_FOR_CELERY_STT", # Status for this processing item
            "uploaded_at": header_doc["uploaded_at"],
            "summary_initial": metadata.get("summary", ""),
            "generalNotes_initial": metadata.get("generalNotes", []),
            "timedNotes_initial": metadata.get("timedNotes", []),
            "transcript_processed": [], # To be filled by STT task
            "therapist_speech_stt": "",
            "patient_speech_stt": ""
        }
        session_processing_data_container.create_item(body=processing_doc) # New container
        current_app.logger.info(f"Session processing data created for ID: {shared_id}")

        # 3. Dispatch STT Celery Task
        process_audio_stt_task.delay(processing_id=shared_id)
        current_app.logger.info(f"STT Celery task dispatched for ID: {shared_id}")

        return jsonify({
            "session_id": shared_id, # This is the main ID client tracks
            "status": "QUEUED_FOR_PROCESSING", # General status to client
            "message": "Session data received and queued for processing."
        }), 202
    except Exception as e:
        current_app.logger.error(f"Error during /sessions/upload (Celery dispatch): {str(e)}", exc_info=True)
        return jsonify({"error": "Internal server error during file submission."}), 500




@sessions_bp.route("/analyze-audio", methods=["POST"])
def analyze_audio():
    if 'audio' not in request.files:
        return jsonify({"error": "No file part"}), 400

    file = request.files['audio']

    if file.filename == '':
        return jsonify({"error": "No selected file"}), 400

    os.makedirs("uploads", exist_ok=True)
    file_path = os.path.join("uploads", file.filename)
    file.save(file_path)

    return jsonify({
        "message": "Audio uploaded successfully",
        "file_path": file_path
    })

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
from database.cosmos import sessions_container, devices_container, processed_data_container, therapists_container, patients_container 
from database.cosmos import get_user_by_id, get_sessions_for_user, search_sessions_by_query, get_session_by_id, processed_data_container
import config

from datetime import datetime
import json
from notifications.fcm import send_fcm_notification
from datetime import timedelta

from azure.storage.blob import BlobServiceClient
from .tasks import process_audio_task




sessions_bp = Blueprint("sessions_bp", __name__)

try:
    blob_service_client = BlobServiceClient.from_connection_string(config.AZURE_STORAGE_CONNECTION_STRING)
except Exception as e:
    print(f"FATAL: Could not initialize Azure Blob Storage client: {e}")
    blob_service_client = None


@sessions_bp.route("/<session_id>/details", methods=["GET"])
@jwt_required()
def get_session_details(session_id):
    try:
        user_id = get_jwt_identity()
        user = get_user_by_id(user_id)

        if not user:
            return jsonify({"error": "Unauthorized"}), 401

        session = get_session_by_id(session_id)

        if not session:
            return jsonify({"error": "Session not found"}), 404

        # Only the patient or therapist involved in this session can access it
        if user["id"] not in [session.get("patient_id"), session.get("therapist_id")]:
            return jsonify({"error": "Forbidden"}), 403

        # Build response
        response = {
        "id": session.get("id"),
        "therapist_id": session.get("therapist_id"),
        "therapist_email": session.get("therapist_email"),
        "therapist_name": session.get("therapist_name"),
        "patient_id": session.get("patient_id"),
        "patient_email": session.get("patient_email"),
        "patient_name": session.get("patient_name"),
        "patient_date_of_birth": session.get("patient_date_of_birth"),
        "treatment_date": session.get("treatment_date"),
        "therapist_speech": session.get("therapist_speech"),
        "patient_speech": session.get("patient_speech"),
        "summary": session.get("summary"),
        "timed_notes": session.get("timed_notes", []),
        "generalNotes": session.get("general_notes", []),
        "positive": session.get("positive", 0.0),
        "neutral": session.get("neutral", 0.0),
        "negative": session.get("negative", 0.0),
        "sentiment_scores": session.get("sentiment_scores", [])
    }

        return jsonify(response), 200

    except Exception as e:
        print(f"[SESSION DETAILS] Error: {str(e)}")
        return jsonify({"error": "Internal server error"}), 500



@sessions_bp.route("/me", methods=["GET"])
@jwt_required()
def get_own_sessions():
    try:
        user_id = get_jwt_identity()
        user = get_user_by_id(user_id)

        if not user:
            return jsonify({"error": "Unauthorized"}), 401

        user_type = user.get("type")
        if user_type not in ["patient", "therapist"]:
            return jsonify([]), 200

        # Build query
        query = """
        SELECT * FROM c WHERE c.{role}_id = @user_id
        """.format(role=user_type)

        params = [{"name": "@user_id", "value": user_id}]
        sessions = list(sessions_container.query_items(
            query=query,
            parameters=params,
            enable_cross_partition_query=True
        ))
        cleaned_sessions = [remove_system_fields(s) for s in sessions]
        return jsonify(cleaned_sessions), 200

    except Exception as e:
        print(f"[GET OWN SESSIONS] Error: {str(e)}")
        return jsonify({"error": "Internal server error"}), 500

def remove_system_fields(doc):
    return {k: v for k, v in doc.items() if not k.startswith("_")}

@sessions_bp.route("/search", methods=["GET"])
@jwt_required()
def search_sessions():
    try:
        user_id = get_jwt_identity()
        user = get_user_by_id(user_id)

        if not user:
            return jsonify({"error": "Unauthorized"}), 401

        if user.get("type") != "therapist":
            return jsonify({"error": "Forbidden: Only therapists can search sessions."}), 403

        query = request.args.get("query", "").strip()
        if not query:
            return jsonify([]), 200  # Empty query returns nothing

        results = search_sessions_by_query(user_id, query)
        detailed_results = []
        for session in results:
            # Build the full response (similar to /sessions/me and /{id}/details)
            detailed_results.append({
                "id": session.get("id"),
                "therapist_id": session.get("therapist_id"),
                "therapist_email": session.get("therapist_email"),
                "therapist_name": session.get("therapist_name"),
                "patient_id": session.get("patient_id"),
                "patient_email": session.get("patient_email"),
                "patient_name": session.get("patient_name"),
                "patient_date_of_birth": session.get("patient_date_of_birth"),
                "treatment_date": session.get("treatment_date"),
                "therapist_speech": session.get("therapist_speech"),
                "patient_speech": session.get("patient_speech"),
                "summary": session.get("summary"),
                "timed_notes": session.get("timed_notes", []),
                "generalNotes": session.get("general_notes", []),
                "positive": session.get("positive", 0.0),
                "neutral": session.get("neutral", 0.0),
                "negative": session.get("negative", 0.0),
                "sentiment_scores": session.get("sentiment_scores", [])
            })
        return jsonify(detailed_results), 200

    except Exception as e:
        print(f"[SEARCH SESSIONS] Error: {str(e)}")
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
        processing_id = str(uuid.uuid4())
        original_filename = audio_file.filename
        
        # Construct a unique blob name, e.g., within a folder for that processing_id
        blob_folder = f"{processing_id}" 
        blob_name = f"{blob_folder}/{original_filename}"


        blob_client = blob_service_client.get_blob_client(
            container=config.AUDIO_UPLOAD_BLOB_CONTAINER_NAME,
            blob=blob_name
        )
        audio_file.seek(0)
        blob_client.upload_blob(audio_file.stream, overwrite=True)
        current_app.logger.info(f"Audio file {original_filename} uploaded to {blob_client.url} for processing ID {processing_id}")

        initial_data_doc = {
            "id": processing_id,
            "therapist_id": metadata["therapist"]["id"],
            "therapist_email": metadata["therapist"].get("email"),
            "patient_id": metadata["patient"]["id"],
            "patient_email": metadata["patient"].get("email"),
            "patient_name": metadata["patient"].get("name"),
            "session_date": metadata.get("session_date"),
            "treatment_date": metadata.get("session_date"),
            "original_filename": original_filename,
            "blob_storage_path": blob_client.url, # URL of the blob
            "blob_container_name": config.AUDIO_UPLOAD_BLOB_CONTAINER_NAME, # Store for task
            "blob_name": blob_name, # Store for task
            "status": "QUEUED_FOR_CELERY",
            "pending_review": True,
            "uploaded_at": datetime.utcnow().isoformat(),
            "generalNotes_initial": metadata.get("generalNotes", []),
            "timedNotes_initial": metadata.get("timedNotes", []),
            "summary_initial": metadata.get("summary", ""),
            "therapist_speech": "", "patient_speech": "", "sentiment_scores": [],
            "sentiment_chart_initial": "", "transcript_processed": [], "summary_ai": ""
        }
        processed_data_container.create_item(body=initial_data_doc)
        current_app.logger.info(f"Initial document created for Celery processing: {processing_id}")

        # Send task to Celery
        process_audio_task.delay(
            processing_id=processing_id,
            # Pass enough info for the task to locate the blob
            # blob_url=blob_client.url, # Or pass container and blob_name
            blob_url=blob_client.url, # Keep it simple for now
            therapist_id=metadata["therapist"]["id"],
            patient_name_for_fcm=metadata["patient"].get("name", "this patient")
        )
        current_app.logger.info(f"Celery task dispatched for processing ID: {processing_id}")

        return jsonify({
            "session_id": processing_id,
            "status": "QUEUED", # As per API spec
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

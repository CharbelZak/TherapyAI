from flask import Blueprint, request, jsonify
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
from database.cosmos import sessions_container, devices_container, processed_data_container, therapists_container, patients_container # adjust import based on actual location
from database.cosmos import get_user_by_id, get_sessions_for_user, search_sessions_by_query, get_session_by_id, processed_data_container
from .config import (
    sessions_container,
    speech_config,
    text_client
)
from datetime import datetime
import json
from notifications.fcm import send_fcm_notification
from datetime import timedelta




sessions_bp = Blueprint("sessions_bp", __name__)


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



@sessions_bp.route('/sessions/upload', methods=['POST'])
@jwt_required()
def upload_audio_session():
    audio_file = request.files.get("audio")
    metadata_json = request.form.get("metadata")

    if not audio_file or not metadata_json:
        return jsonify({"error": "Missing audio or metadata"}), 400

    try:
        metadata = json.loads(metadata_json)
    except Exception:
        return jsonify({"error": "Invalid JSON in metadata"}), 400

    therapist_id = metadata["therapist"]["id"]
    therapist_email = metadata["therapist"]["email"]
    patient_id = metadata["patient"]["id"]
    patient_email = metadata["patient"]["email"]
    treatment_date = metadata.get("session_date")
    general_notes = metadata.get("generalNotes", [])
    timed_notes = metadata.get("timedNotes", [])
    summary = metadata.get("summary", "")

    try:
        with NamedTemporaryFile(suffix=".wav", delete=False) as tmp:
            raw_path = tmp.name.replace(".wav", ".mp4")
            with open(raw_path, "wb") as f:
                f.write(audio_file.read())

            audio = AudioSegment.from_file(raw_path, format="mp4")
            audio = audio.set_channels(2).set_frame_rate(16000).set_sample_width(2)
            audio.export(tmp.name, format="wav")
            wav_path = tmp.name

        audio_config = AudioConfig(filename=wav_path)
        speech_config.set_service_property("speechServiceConnection.diarizationEnabled", "True", speechsdk.ServicePropertyChannel.UriQueryParameter)
        speech_config.set_service_property("speechServiceConnection.audioChannelCount", "2", speechsdk.ServicePropertyChannel.UriQueryParameter)
        speech_config.set_service_property("speechServiceConnection.enableSeparateRecognitionPerChannel", "True", speechsdk.ServicePropertyChannel.UriQueryParameter)

        transcriber = speechsdk.transcription.ConversationTranscriber(speech_config=speech_config, audio_config=audio_config)
        transcriber.properties.set_property(speechsdk.PropertyId.SpeechServiceConnection_RecoLanguage, "he-IL")

        transcripts = []
        speaker_map = {}
        done = False

        def format_timestamp(offset):
            seconds = offset / 10_000_000  # convert 100-nanosecond units to seconds
            return str(timedelta(seconds=round(seconds, 3)))

        def transcribed_handler(evt):
            sid = getattr(evt.result, "speaker_id", None)
            text = evt.result.text
            offset = evt.result.offset
            transcripts.append({"speaker_id": sid, "text": text, "timestamp": format_timestamp(offset)})

        def stop_cb(evt):
            nonlocal done
            done = True

        transcriber.transcribed.connect(transcribed_handler)
        transcriber.session_stopped.connect(stop_cb)
        transcriber.canceled.connect(stop_cb)

        transcriber.start_transcribing_async().get()
        while not done:
            time.sleep(0.5)
        transcriber.stop_transcribing_async().get()

        del transcriber
        del audio_config

        for _ in range(5):
            try:
                os.remove(wav_path)
                break
            except PermissionError:
                time.sleep(0.2)

        speaker_order = []
        for t in transcripts:
            sid = t["speaker_id"]
            if sid and sid not in speaker_map:
                speaker_order.append(sid)
                speaker_map[sid] = None

        if len(speaker_order) >= 2:
            speaker_map[speaker_order[0]] = "Therapist"
            speaker_map[speaker_order[1]] = "Patient"
        elif len(speaker_order) == 1:
            speaker_map[speaker_order[0]] = "Patient"
        else:
            return jsonify({"error": "No speakers detected in audio"}), 400

        therapist_lines = [t["text"] for t in transcripts if speaker_map.get(t["speaker_id"]) == "Therapist"]
        patient_lines = [t["text"] for t in transcripts if speaker_map.get(t["speaker_id"]) == "Patient"]

        therapist_text = " ".join(therapist_lines)
        patient_text = " ".join(patient_lines)
        patient_sentences = [s.strip() for s in patient_text.split(".") if s.strip()]
        sentiment_scores = analyze_sentiment(patient_sentences)
        sentiment_chart = create_sentiment_chart(patient_sentences, sentiment_scores)

        session_id = str(uuid.uuid4())
        session_data = {
            "id": session_id,
            "therapist_id": therapist_id,
            "therapist_email": therapist_email,
            "patient_id": patient_id,
            "patient_email": patient_email,
            "treatment_date": treatment_date,
            "therapist_speech": therapist_text,
            "patient_speech": patient_text,
            "summary": summary,
            "generalNotes": general_notes,
            "timed_notes": timed_notes,
            "sentiment_scores": [
                {
                    "sentence": t["text"],
                    "timestamp": t["timestamp"],
                    "positive": round(score.positive, 2),
                    "neutral": round(score.neutral, 2),
                    "negative": round(score.negative, 2)
                }
                for t, score in zip(
                    [t for t in transcripts if speaker_map.get(t["speaker_id"]) == "Patient"],
                    sentiment_scores
                )
            ],

            "sentiment_chart": sentiment_chart
        }

        processed_data_container.create_item(session_data)

        device_query = "SELECT c.token FROM c WHERE c.user_id=@uid"
        device_params = [{"name": "@uid", "value": therapist_id}]
        device_tokens = list(devices_container.query_items(query=device_query, parameters=device_params, enable_cross_partition_query=True))

        payload = {
            "notification_type": "SESSION_READY",
            "title": "Session Ready for Review",
            "body": f"The transcript for your session with patient is ready.",
            "dataId": session_id
        }

        for device in device_tokens:
            token = device.get("token")
            if token:
                send_fcm_notification(token, payload)

        return jsonify({
            "session_id": session_id,
            "status": "PROCESSING",
            "message": "Session data received and queued for processing."
        }), 200

    except Exception as e:
        print(f"[UPLOAD SESSION] Internal server error: {str(e)}")
        return jsonify({"error": "Internal server error"}), 500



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

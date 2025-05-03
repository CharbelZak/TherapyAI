from flask import Blueprint, request, jsonify
from flask_jwt_extended import jwt_required, get_jwt_identity
from azure.cosmos import exceptions
from database.cosmos import get_user_by_id, get_sessions_for_user, search_sessions_by_query, get_session_by_id, processed_data_container
from database.cosmos import sessions_container, devices_container # adjust import based on actual location
from datetime import datetime
from azure.cosmos.exceptions import CosmosResourceNotFoundError
import json

data_bp = Blueprint("data", __name__)


@data_bp.route("/data/pending", methods=["GET"])
@jwt_required()
def get_pending_data():
    try:
        user_id = get_jwt_identity()
        current_user = get_user_by_id(user_id)

        if not current_user or current_user.get("type") != "therapist":
            return jsonify({"error": "Forbidden: Only therapists can access pending data"}), 403

        # Query processed_data where therapist_id matches and pending review is True
        query = """
        SELECT c.id, c.patient_name, c.session_date, c.summary
        FROM c WHERE c.therapist_id = @tid AND c.pending_review = true
        """
        params = [{"name": "@tid", "value": user_id}]

        items = list(processed_data_container.query_items(
            query=query,
            parameters=params,
            enable_cross_partition_query=True
        ))

        results = []
        for item in items:
            # Optional formatting of the session date
            session_date = item.get("session_date")
            if session_date:
                try:
                    dt = datetime.strptime(session_date, "%Y-%m-%d")
                    formatted_date = dt.strftime("%d-%m-%Y")
                except ValueError:
                    formatted_date = session_date  # fallback
            else:
                formatted_date = None

            results.append({
                "id": item.get("id"),
                "patientName": item.get("patient_name"),
                "sessionDate": formatted_date,
                "summaryPreview": item.get("summary")
            })

        return jsonify(results), 200

    except Exception as e:
        print(f"[ERROR] /data/pending: {str(e)}")
        return jsonify({"error": "Internal server error"}), 500


@data_bp.route("/data/transcript/<string:data_id>", methods=["GET"])
@jwt_required()
def get_transcript_detail(data_id):
    try:
        user_id = get_jwt_identity()
        current_user = get_user_by_id(user_id)

        if not current_user:
            return jsonify({"error": "Unauthorized"}), 401

        if current_user.get("type") != "therapist":
            return jsonify({"error": "Forbidden: Only therapists can access transcripts"}), 403

        # Lookup in processed_data_container
        query = "SELECT * FROM c WHERE c.id=@id"
        params = [{"name": "@id", "value": data_id}]
        items = list(processed_data_container.query_items(
            query=query,
            parameters=params,
            enable_cross_partition_query=True
        ))

        if not items:
            return jsonify({"error": "Not Found"}), 404

        data = items[0]

        if data.get("therapist_id") != user_id:
            return jsonify({"error": "Forbidden: Therapist not authorized for this data"}), 403

        transcript = data.get("transcript", [])

        response = {
            "patientName": data.get("patient_name"),
            "sessionDate": data.get("session_date"),
            "summary": data.get("summary", ""),
            "transcript": transcript
        }

        return jsonify(response), 200

    except Exception as e:
        print(f"[GET TRANSCRIPT DETAIL] Error: {str(e)}")
        return jsonify({"error": "Internal Server Error"}), 500




@data_bp.route("/data/transcript/<string:data_id>", methods=["PUT"])
@jwt_required()
def submit_final_transcript(data_id):
    try:
        user_id = get_jwt_identity()
        current_user = get_user_by_id(user_id)

        if not current_user or current_user.get("type") != "therapist":
            return jsonify({"error": "Forbidden: Only therapists can submit transcripts"}), 403

        raw_data = request.get_data(as_text=True)

        try:
            transcript = json.loads(raw_data)
            if not isinstance(transcript, list):
                raise ValueError("Transcript must be a list")
        except (json.JSONDecodeError, ValueError):
            return jsonify({"error": "Bad Request: Invalid JSON string format in the body"}), 400

        # Fetch the existing processed data
        try:
            item = processed_data_container.read_item(item=data_id, partition_key=user_id)
        except CosmosResourceNotFoundError:
            return jsonify({"error": "Not Found: No processed data with the given ID"}), 404

        if item.get("therapist_id") != user_id:
            return jsonify({"error": "Forbidden: This therapist cannot finalize this data"}), 403

        if not item.get("pending_review", True):
            return jsonify({"error": "Conflict: This data has already been finalized"}), 409

        # Update the item with final transcript and mark as finalized
        item["final_transcript"] = transcript
        item["pending_review"] = False
        item["finalized_at"] = datetime.utcnow().isoformat()

        processed_data_container.replace_item(item=data_id, body=item)
        # Insert into sessions_container
        sessions_container.create_item(body=item)

        return "", 204  # No Content

    except Exception as e:
        print(f"[ERROR] /data/transcript/{data_id}: {str(e)}")
        return jsonify({"error": "Internal Server Error"}), 500

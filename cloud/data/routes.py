#data/routes.py
from flask import Blueprint, request, jsonify, current_app
from flask_jwt_extended import jwt_required, get_jwt_identity
from azure.cosmos import exceptions
from database.cosmos import get_user_by_id, get_sessions_for_user, search_sessions_by_query, get_session_by_id, processed_data_container
from database.cosmos import sessions_container, devices_container # adjust import based on actual location
from datetime import datetime
from azure.cosmos.exceptions import CosmosResourceNotFoundError
import json
from sessions.utils import analyze_sentiment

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




# @data_bp.route("/data/transcript/<string:data_id>", methods=["PUT"])
# @jwt_required()
# def submit_final_transcript(data_id):
#     try:
#         user_id = get_jwt_identity()
#         current_user = get_user_by_id(user_id)

#         if not current_user or current_user.get("type") != "therapist":
#             return jsonify({"error": "Forbidden: Only therapists can submit transcripts"}), 403

#         raw_data = request.get_data(as_text=True)

#         try:
#             transcript = json.loads(raw_data)
#             if not isinstance(transcript, list):
#                 raise ValueError("Transcript must be a list")
#         except (json.JSONDecodeError, ValueError):
#             return jsonify({"error": "Bad Request: Invalid JSON string format in the body"}), 400

#         # Fetch the existing processed data
#         try:
#             item = processed_data_container.read_item(item=data_id, partition_key=user_id)
#         except CosmosResourceNotFoundError:
#             return jsonify({"error": "Not Found: No processed data with the given ID"}), 404

#         if item.get("therapist_id") != user_id:
#             return jsonify({"error": "Forbidden: This therapist cannot finalize this data"}), 403

#         if not item.get("pending_review", True):
#             return jsonify({"error": "Conflict: This data has already been finalized"}), 409

#         # Update the item with final transcript and mark as finalized
#         item["final_transcript"] = transcript
#         item["pending_review"] = False
#         item["finalized_at"] = datetime.utcnow().isoformat()

#         processed_data_container.replace_item(item=data_id, body=item)
#         # Insert into sessions_container
#         sessions_container.create_item(body=item)

#         return "", 204  # No Content

#     except Exception as e:
#         print(f"[ERROR] /data/transcript/{data_id}: {str(e)}")
#         return jsonify({"error": "Internal Server Error"}), 500



@data_bp.route("/transcript/<string:data_id>", methods=["PUT"]) # API Spec pg. 13
@jwt_required()
def submit_final_transcript(data_id):
    try:
        user_id = get_jwt_identity()
        current_user = get_user_by_id(user_id)

        if not current_user or current_user.get("type") != "therapist":
            return jsonify({"error": "Forbidden: Only therapists can submit transcripts"}), 403

        # API Spec: Client sends the body as a raw JSON string (an array)
        raw_json_string_body = request.get_data(as_text=True)
        try:
            final_edited_transcript = json.loads(raw_json_string_body) # This is List<SessionTranscriptResponse>
            if not isinstance(final_edited_transcript, list):
                raise ValueError("Transcript must be a list of segments.")
        except (json.JSONDecodeError, ValueError) as e:
            current_app.logger.warning(f"Invalid JSON string format in PUT /data/transcript/{data_id}: {e}")
            return jsonify({"error": "Bad Request: Invalid JSON string format in the body"}), 400

        # Fetch the existing processed data
        try:
            # Assuming therapist_id was used as partition key or you query appropriately
            # For simplicity, let's assume we query by ID and check therapist_id after retrieval.
            # This needs to be efficient. If therapist_id is PK for processed_data, use it.
            query = "SELECT * FROM c WHERE c.id = @data_id"
            params = [{"name": "@data_id", "value": data_id}]
            items = list(processed_data_container.query_items(query=query, parameters=params, enable_cross_partition_query=True))
            if not items:
                 return jsonify({"error": "Not Found: No processed data with the given ID"}), 404
            item_to_finalize = items[0]
        except CosmosResourceNotFoundError: # This exception type is for point reads usually
            return jsonify({"error": "Not Found: No processed data with the given ID"}), 404

        if item_to_finalize.get("therapist_id") != user_id:
            return jsonify({"error": "Forbidden: This therapist cannot finalize this data"}), 403

        if not item_to_finalize.get("pending_review", True): # Or check status != "COMPLETED_PENDING_REVIEW"
            return jsonify({"error": "Conflict: This data has already been finalized or is not in a reviewable state"}), 409

        # Pipeline Step 5: Re-run sentiment analysis on the finalized patient transcript
        final_patient_speech_parts = [
            seg.get("text", "") for seg in final_edited_transcript if seg.get("speaker", "").lower() == "patient"
        ]
        final_patient_text = " ".join(final_patient_speech_parts)
        
        final_sentiment_scores_for_api = []
        # The API spec for FinalSessionDetailResponse (pg. 9) has "sentiment_scores" which includes:
        # { "therapist_sentence", "therapist_sentence_time", "patient_sentence", "patient_sentence_time", "positive", "neutral", "negative" }
        # This structure is complex to regenerate perfectly from just the edited transcript unless timestamps are preserved and re-aligned.
        # For now, let's generate overall sentiment for the patient's final text or per patient segment.
        # Let's simplify and store sentiment per *edited* patient sentence/segment.
        
        # A more practical approach for "sentiment_scores" in the final session object:
        # Iterate through the final_edited_transcript. For each patient segment, analyze sentiment.
        final_sentiment_analysis_results = []
        if final_patient_speech_parts:
            # Assuming each "text" part from patient is a sentence or analysable unit
            raw_sentiment_outputs = analyze_sentiment(final_patient_speech_parts) # List of TextAnalytics ConfidenceScores
            for i, seg_text in enumerate(final_patient_speech_parts):
                if i < len(raw_sentiment_outputs):
                    score = raw_sentiment_outputs[i]
                    final_sentiment_analysis_results.append({
                        "sentence": seg_text, # This is the patient sentence
                        # "timestamp": find corresponding timestamp from final_edited_transcript if needed
                        "positive": round(score.positive, 3),
                        "neutral": round(score.neutral, 3),
                        "negative": round(score.negative, 3)
                    })
        
        # Update the item in processed_data (or create a new one in sessions_container)
        item_to_finalize["final_transcript_edited"] = final_edited_transcript # Store the edited version
        item_to_finalize["pending_review"] = False
        item_to_finalize["status"] = "FINALIZED"
        item_to_finalize["finalized_at"] = datetime.utcnow().isoformat()
        # Update sentiment based on final edits
        item_to_finalize["patient_speech_final"] = final_patient_text
        # item_to_finalize["sentiment_scores_final"] = final_sentiment_analysis_results # Store the new analysis

        processed_data_container.replace_item(item=item_to_finalize["id"], body=item_to_finalize)
        current_app.logger.info(f"Data ID {data_id} finalized by therapist {user_id}.")

        # Now, create the entry in 'sessions_container' as per API implications (pg. 9 FinalSessionDetailResponse)
        # This will be the source for GET /sessions/{sessionId}/details
        final_session_doc = {
            "id": item_to_finalize.get("id"), # Use the same ID
            "sessionId": item_to_finalize.get("id"), # As per API spec field name
            "therapist_id": item_to_finalize.get("therapist_id"),
            "therapist_email": item_to_finalize.get("therapist_email"),
            "therapist_name": get_user_by_id(item_to_finalize.get("therapist_id")).get("userFullName"), # Fetch if not stored
            "patient_id": item_to_finalize.get("patient_id"),
            "patient_email": item_to_finalize.get("patient_email"),
            "patient_name": item_to_finalize.get("patient_name"), # Should be stored in processed_data
            "patient_date_of_birth": get_user_by_id(item_to_finalize.get("patient_id")).get("dateOfBirth"), # Fetch
            "treatment_date": item_to_finalize.get("session_date"), # Or "session_date"
            # Store the AI-processed speech (therapist might not edit their own fully)
            "therapist_speech": item_to_finalize.get("therapist_speech"), 
            "patient_speech": final_patient_text, # The finalized patient speech
            "summary": item_to_finalize.get("summary_initial"), # Or allow therapist to edit summary too
            "timed_notes": item_to_finalize.get("timedNotes_initial", []), # From initial upload
            "generalNotes": item_to_finalize.get("generalNotes_initial", []),
            # Reconstruct sentiment_scores to match the complex API spec structure if possible,
            # or simplify the API spec for this. For now, storing the per-sentence analysis.
            "sentiment_scores": final_sentiment_analysis_results, # List of {sentence, positive, neutral, negative} for patient
            # Calculate overall positive, neutral, negative from final_sentiment_analysis_results
            "positive": round(sum(s['positive'] for s in final_sentiment_analysis_results) / len(final_sentiment_analysis_results), 3) if final_sentiment_analysis_results else 0.0,
            "neutral": round(sum(s['neutral'] for s in final_sentiment_analysis_results) / len(final_sentiment_analysis_results), 3) if final_sentiment_analysis_results else 0.0,
            "negative": round(sum(s['negative'] for s in final_sentiment_analysis_results) / len(final_sentiment_analysis_results), 3) if final_sentiment_analysis_results else 0.0,
            "final_transcript": final_edited_transcript # The actual edited full transcript for display
        }
        sessions_container.upsert_item(body=final_session_doc) # Use upsert
        current_app.logger.info(f"Final session document created/updated in sessions_container for ID: {data_id}")

        return "", 204  # No Content, as per API Spec

    except Exception as e:
        current_app.logger.error(f"Error in PUT /data/transcript/{data_id}: {str(e)}", exc_info=True)
        return jsonify({"error": "Internal Server Error"}), 500

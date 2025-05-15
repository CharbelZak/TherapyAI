# seed_database_v2.py
import uuid
import bcrypt
from datetime import datetime, timedelta, timezone
import os
import json
import random # For more varied data
import config

from dotenv import load_dotenv
load_dotenv()

from azure.cosmos import CosmosClient, exceptions as cosmos_exceptions

# --- Configuration ---
COSMOS_URI = os.getenv("COSMOS_URI")
COSMOS_KEY = os.getenv("COSMOS_KEY")
COSMOS_DATABASE_NAME = os.getenv("COSMOS_DATABASE_NAME", "therapydb")

if not all([COSMOS_URI, COSMOS_KEY]):
    print("FATAL: COSMOS_URI and COSMOS_KEY environment variables must be set.")
    exit(1)

# --- Initialize Cosmos DB Client (Ensure container names match your latest setup) ---
try:
    client = CosmosClient(COSMOS_URI, credential=COSMOS_KEY)
    database = client.get_database_client(COSMOS_DATABASE_NAME)
    
    users_container = database.get_container_client("users_container")
    user_tokens_container = database.get_container_client("user_tokens_container")
    session_headers_container = database.get_container_client("session_headers_container")
    session_processing_data_container = database.get_container_client("session_processing_data_container")
    session_details_container = database.get_container_client("session_details_container")
    devices_container = database.get_container_client("devices_container")
    
    print("Successfully connected to Cosmos DB and initialized container clients.")
except Exception as e:
    print(f"FATAL: Error connecting to Cosmos DB or initializing containers: {e}")
    exit(1)

# --- Helper Functions ---
def hash_password(password: str) -> str:
    return bcrypt.hashpw(password.encode('utf-8'), bcrypt.gensalt()).decode('utf-8')

def format_timestamp_from_ticks(ticks: int) -> str:
    if ticks is None: return "0:00:00.000"
    seconds = ticks / 10_000_000.0
    return str(timedelta(seconds=round(seconds, 3)))

def generate_mock_transcript_with_sentence_timestamps(num_patient_sentences=5, num_therapist_interjections=2):
    """Generates a mock transcript with {speaker, text, timestamp} for each sentence."""
    transcript = []
    current_time_ticks = 0  # Start at 0 ticks (beginning of audio)
    sentence_duration_ticks = 5 * 10_000_000 # Avg 5 seconds per sentence in ticks
    
    patient_sentences_base = [
        "I've been feeling more anxious lately.", "Work has been incredibly stressful.",
        "I'm not sleeping well because of it.", "Sometimes I feel a bit lost.",
        "I'm trying the techniques we discussed.", "It's hard to stay consistent.",
        "My family has noticed I'm more irritable.", "I hope these sessions can provide some clarity.",
        "Thank you for listening, Doctor.", "I appreciate your guidance."
    ]
    therapist_sentences_base = [
        "I understand. Can you tell me more about that?", "That sounds challenging. How are you coping?",
        "Let's explore that feeling a bit.", "What specifically about work is causing stress?",
        "Remember the grounding exercises we talked about?", "That's a positive step."
    ]
    random.shuffle(patient_sentences_base)
    random.shuffle(therapist_sentences_base)

    speaker_turn = "Patient" # Start with patient
    patient_sentence_count = 0
    therapist_sentence_count = 0

    for i in range(num_patient_sentences + num_therapist_interjections):
        sentence_text = ""
        if speaker_turn == "Patient" and patient_sentence_count < num_patient_sentences:
            sentence_text = patient_sentences_base[patient_sentence_count % len(patient_sentences_base)]
            patient_sentence_count += 1
            speaker_turn = "Therapist" if therapist_sentence_count < num_therapist_interjections else "Patient"
        elif speaker_turn == "Therapist" and therapist_sentence_count < num_therapist_interjections:
            sentence_text = therapist_sentences_base[therapist_sentence_count % len(therapist_sentences_base)]
            therapist_sentence_count +=1
            speaker_turn = "Patient"
        elif patient_sentence_count < num_patient_sentences: # Fallback if therapist sentences run out
             sentence_text = patient_sentences_base[patient_sentence_count % len(patient_sentences_base)]
             patient_sentence_count +=1
        else:
            break # Should not happen if logic is correct

        transcript.append({
            "speaker": speaker_turn if i % 2 == 1 else "Patient", # Alternate for this mock
            "text": sentence_text,
            "timestamp": format_timestamp_from_ticks(current_time_ticks)
        })
        current_time_ticks += sentence_duration_ticks + random.randint(1,3) * 1_000_000 # Add some variability
        
    return transcript

# --- Data Creation Functions ---
def create_user_item(number, user_type="patient"):
    user_id = str(uuid.uuid4())
    if user_type == "patient":
        email = f"patient{number}@example.health"
        full_name = f"Patient {number} Doe"
        password_plain = f"PatientPass{number}!"
        dob_offset = 20 + number
    else: # therapist
        email = f"therapist{number}@example.health"
        full_name = f"Dr. Therapist {number} Smith"
        password_plain = f"TherapistPass{number}!"
        dob_offset = 30 + number
    
    return {
        "id": user_id, # PK for users_container
        # "user_id": user_id, # Often redundant if id is the user_id
        "email": email,
        "password": hash_password(password_plain),
        "userFullName": full_name,
        "fullName": full_name, 
        "type": user_type,
        "dateOfBirth": (datetime.now(timezone.utc) - timedelta(days=365 * dob_offset)).strftime("%Y-%m-%d"),
        "pictureUrl": f"https://i.pravatar.cc/150?u={email}", # Placeholder avatar
        "registrationDate": datetime.now(timezone.utc).isoformat(),
        **( {"specialization": random.choice(["CBT", "Psychodynamic", "Family Therapy"])} if user_type == "therapist" else {} )
    }

def seed_users(num_patients=5, num_therapists=5):
    print("\n--- Seeding Users ---")
    created_patients_list = []
    for i in range(1, num_patients + 1):
        patient_data = create_user_item(i, "patient")
        try:
            users_container.upsert_item(patient_data)
            created_patients_list.append(patient_data)
            print(f"  Upserted patient: {patient_data['email']} (ID: {patient_data['id']})")
        except cosmos_exceptions.CosmosHttpResponseError as e:
            print(f"  Error upserting patient {patient_data['email']}: {e}")
    
    created_therapists_list = []
    for i in range(1, num_therapists + 1):
        therapist_data = create_user_item(i, "therapist")
        try:
            users_container.upsert_item(therapist_data)
            created_therapists_list.append(therapist_data)
            print(f"  Upserted therapist: {therapist_data['email']} (ID: {therapist_data['id']})")
        except cosmos_exceptions.CosmosHttpResponseError as e:
            print(f"  Error upserting therapist {therapist_data['email']}: {e}")
    return created_patients_list, created_therapists_list

def seed_sessions(therapists, patients):
    if not therapists or not patients:
        print("Cannot seed sessions without therapists and patients.")
        return

    print("\n--- Seeding Sessions (Various States) ---")
    session_counter = 0

    for therapist_idx, therapist in enumerate(therapists):
        for patient_idx, patient in enumerate(patients):
            if session_counter >= (len(therapists) * 2): # Limit total sessions to avoid too much data
                 break
            
            session_id = str(uuid.uuid4())
            session_date_dt = datetime.now(timezone.utc) - timedelta(days=random.randint(1, 60))
            session_date_str = session_date_dt.strftime("%Y-%m-%d")
            uploaded_at_iso = (session_date_dt - timedelta(hours=random.randint(1,5))).isoformat()

            # Determine session state for variety
            # State 1: Freshly uploaded, queued for STT
            # State 2: STT complete, pending therapist review
            # State 3: Fully finalized
            session_state_roll = random.randint(1, 3)
            
            # --- Common Header Document ---
            header_doc = {
                "id": session_id, # PK for session_headers_container
                "sessionId": session_id,
                "therapist_id": therapist["id"], # Partition Key for session_headers_container
                "therapist_name": therapist["userFullName"],
                "patient_id": patient["id"],
                "patient_name": patient["userFullName"],
                "treatment_date": session_date_str,
                "summary_preview": f"Initial summary for session on {session_date_str}...",
                "overall_sentiment_positive": 0.0, "overall_sentiment_neutral": 1.0, "overall_sentiment_negative": 0.0,
                "uploaded_at": uploaded_at_iso,
                "last_updated_at": uploaded_at_iso
            }

            # --- Common Processing Document Base ---
            processing_doc_base = {
                "id": session_id, # PK for session_processing_data_container
                "header_id": session_id,
                "therapist_id": therapist["id"],
                "patient_id": patient["id"],
                "patient_name": patient["userFullName"],
                "session_date": session_date_str,
                "original_filename": f"session_audio_{session_id[:8]}.mp4",
                "blob_storage_path": f"https://{os.getenv('AZURE_STORAGE_ACCOUNT_NAME', 'yourstorage')}.blob.core.windows.net/{config.AUDIO_UPLOAD_BLOB_CONTAINER_NAME}/{session_id}/session_audio.mp4",
                "blob_container_name": config.AUDIO_UPLOAD_BLOB_CONTAINER_NAME,
                "blob_name": f"{session_id}/session_audio.mp4",
                "uploaded_at": uploaded_at_iso,
                "summary_initial": f"Therapist summary for session on {session_date_str} with {patient['userFullName']}.",
                "generalNotes_initial": ["Patient discussed work stress.", "Followed up on previous homework."],
                "timedNotes_initial": [{"timestamp": "0:02:30.000", "note": "Patient mentioned deadline pressure."}],
            }

            if session_state_roll == 1: # State 1: Queued for STT
                header_doc["status"] = "PROCESSING_STT" # Header shows STT is happening
                header_doc["processing_id_link"] = session_id
                
                processing_doc = {**processing_doc_base, "status": "QUEUED_FOR_CELERY_STT"}
                
                try:
                    session_headers_container.upsert_item(header_doc)
                    session_processing_data_container.upsert_item(processing_doc)
                    print(f"  Created QUEUED_FOR_CELERY_STT session: {session_id} (T:{therapist_idx+1}-P:{patient_idx+1})")
                except Exception as e: print(f"  Error creating QUEUED session {session_id}: {e}")

            elif session_state_roll == 2: # State 2: Pending Therapist Review
                header_doc["status"] = "COMPLETED_PENDING_REVIEW"
                header_doc["processing_id_link"] = session_id
                header_doc["last_updated_at"] = (datetime.fromisoformat(uploaded_at_iso) + timedelta(minutes=random.randint(5,15))).isoformat()

                mock_stt_transcript = generate_mock_transcript_with_sentence_timestamps()
                processing_doc = {
                    **processing_doc_base,
                    "status": "COMPLETED_PENDING_REVIEW",
                    "transcript_processed": mock_stt_transcript,
                    "therapist_speech_stt": " ".join([s["text"] for s in mock_stt_transcript if s["speaker"]=="Therapist"]),
                    "patient_speech_stt": " ".join([s["text"] for s in mock_stt_transcript if s["speaker"]=="Patient"]),
                    "stt_processed_at": header_doc["last_updated_at"]
                }
                try:
                    session_headers_container.upsert_item(header_doc)
                    session_processing_data_container.upsert_item(processing_doc)
                    print(f"  Created PENDING_REVIEW session: {session_id} (T:{therapist_idx+1}-P:{patient_idx+1})")
                except Exception as e: print(f"  Error creating PENDING_REVIEW session {session_id}: {e}")

            elif session_state_roll == 3: # State 3: Finalized
                header_doc["status"] = "FINALIZED"
                header_doc["finalized_session_details_id"] = session_id
                finalized_time = (datetime.fromisoformat(uploaded_at_iso) + timedelta(hours=random.randint(1,3))).isoformat()
                header_doc["last_updated_at"] = finalized_time

                # Mock what would be in processing_doc before finalization
                mock_stt_transcript = generate_mock_transcript_with_sentence_timestamps()
                # Assume therapist made minor or no edits for this seed
                final_edited_transcript = mock_stt_transcript 
                
                patient_speech_segments = [s["text"] for s in final_edited_transcript if s["speaker"] == "Patient"]
                mock_final_sentiment_scores = []
                # Simple mock sentiment for seeding
                pos, neu, neg = round(random.uniform(0.2,0.7),3), round(random.uniform(0.1,0.5),3), round(random.uniform(0.0,0.3),3)
                total = pos+neu+neg
                pos, neu, neg = round(pos/total,3), round(neu/total,3), round(neg/total,3) # Normalize
                header_doc["overall_sentiment_positive"] = pos
                header_doc["overall_sentiment_neutral"] = neu
                header_doc["overall_sentiment_negative"] = neg
                for sent in patient_speech_segments:
                    s_pos, s_neu, s_neg = round(random.uniform(0,1),3), round(random.uniform(0,1),3), round(random.uniform(0,1),3)
                    s_total = s_pos+s_neu+s_neg
                    mock_final_sentiment_scores.append({"sentence":sent, "positive":round(s_pos/s_total,3) if s_total else 0, "neutral":round(s_neu/s_total,3) if s_total else 0, "negative":round(s_neg/s_total,3) if s_total else 0})


                details_doc = {
                    "id": session_id, # PK for session_details_container
                    "sessionId": session_id,
                    "therapist_id": therapist["id"], "therapist_name": therapist["userFullName"], "therapist_email": therapist["email"],
                    "patient_id": patient["id"], "patient_name": patient["userFullName"], "patient_email": patient["email"],
                    "patient_date_of_birth": patient.get("dateOfBirth"),
                    "treatment_date": session_date_str,
                    "full_final_therapist_speech": " ".join([s["text"] for s in final_edited_transcript if s["speaker"]=="Therapist"]),
                    "full_final_patient_speech": " ".join(patient_speech_segments),
                    "final_edited_transcript_segments": final_edited_transcript,
                    "detailed_summary_final": processing_doc_base["summary_initial"] + " Patient showed improvement.",
                    "detailed_timed_notes_final": processing_doc_base["timedNotes_initial"],
                    "detailed_general_notes_final": processing_doc_base["generalNotes_initial"],
                    "final_sentiment_scores_per_segment": mock_final_sentiment_scores,
                    "overall_positive_final": pos, "overall_neutral_final": neu, "overall_negative_final": neg,
                    "final_sentiment_chart_base64": "", # Can generate if utils are callable
                    "finalized_at_timestamp": finalized_time,
                    "original_processed_data_id": session_id # In this new model, it's the same ID
                }
                try:
                    session_headers_container.upsert_item(header_doc)
                    session_details_container.upsert_item(details_doc)
                    # Optionally, create an ARCHIVED record in session_processing_data_container or delete
                    archived_processing_doc = {**processing_doc_base, "status": "ARCHIVED_FINALIZED", "final_transcript_edited_payload": final_edited_transcript}
                    session_processing_data_container.upsert_item(archived_processing_doc)
                    print(f"  Created FINALIZED session: {session_id} (T:{therapist_idx+1}-P:{patient_idx+1})")
                except Exception as e: print(f"  Error creating FINALIZED session {session_id}: {e}")
            
            session_counter += 1
            if session_counter >= (len(therapists) * 2): break # Ensure we don't create too many
        if session_counter >= (len(therapists) * 2): break

def main():
    confirm = input("This script will add/update data in your Cosmos DB. THIS IS DESTRUCTIVE IF IDs COLLIDE. Are you sure? (yes/no): ")
    if confirm.lower() != 'yes':
        print("Seeding cancelled.")
        return

    patients, therapists = seed_users(num_patients=5, num_therapists=3) # Create 5 patients, 3 therapists
    seed_sessions(therapists, patients) # Will try to create up to 3*2=6 varied sessions

    print("\n--- Database Seeding Attempt Complete ---")
    print("Please verify the data in Azure Portal Data Explorer.")

if __name__ == "__main__":
    main()
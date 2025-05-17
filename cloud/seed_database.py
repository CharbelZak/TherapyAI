# seed_database_v2.py
import uuid
import bcrypt
from datetime import datetime, timedelta, timezone
import os
import json
import random
import config # Assuming this is your config.py

from dotenv import load_dotenv
load_dotenv()

from azure.cosmos import CosmosClient, exceptions as cosmos_exceptions

# --- Configuration ---
COSMOS_URI = config.COSMOS_URI
COSMOS_KEY = config.COSMOS_KEY
COSMOS_DATABASE_NAME = config.COSMOS_DATABASE_NAME

if not all([COSMOS_URI, COSMOS_KEY]):
    print("FATAL: COSMOS_URI and COSMOS_KEY environment variables must be set.")
    exit(1)

# --- Initialize Cosmos DB Client ---
try:
    client = CosmosClient(COSMOS_URI, credential=COSMOS_KEY)
    database = client.get_database_client(COSMOS_DATABASE_NAME)
    
    users_container = database.get_container_client("users_container")
    session_headers_container = database.get_container_client("session_headers_container")
    session_processing_data_container = database.get_container_client("session_processing_data_container")
    session_details_container = database.get_container_client("session_details_container")
    devices_container = database.get_container_client("devices_container") # Needed for FCM in tasks
    
    print("Successfully connected to Cosmos DB and initialized container clients.")
except Exception as e:
    print(f"FATAL: Error connecting to Cosmos DB or initializing containers: {e}")
    exit(1)

# --- Helper Functions ---
def hash_password(password: str) -> str:
    return bcrypt.hashpw(password.encode('utf-8'), bcrypt.gensalt()).decode('utf-8')

def format_timestamp_from_ticks(ticks: int) -> str:
    if ticks is None: return "0:00:00.000"
    seconds_float = ticks / 10_000_000.0
    td = timedelta(seconds=seconds_float)
    total_seconds_int = int(td.total_seconds())
    hours, minutes, secs = total_seconds_int // 3600, (total_seconds_int % 3600) // 60, total_seconds_int % 60
    milliseconds = td.microseconds // 1000
    return f"{hours:01}:{minutes:02}:{secs:02}.{milliseconds:03}"

def generate_mock_transcript_sentences(num_turns=5):
    """Generates a flat list of transcript sentences [{speaker, text, timestamp}, ...]."""
    segments, current_time_ticks = [], 0
    p_base = ["I've been feeling quite overwhelmed lately.", "The project at work is causing a lot of stress.", 
              "I find it hard to switch off in the evenings.", "Sleep has been a bit disturbed too.", 
              "I tried that breathing exercise, it helped a bit.", "It's just hard to maintain focus sometimes.",
              "I had a disagreement with my partner yesterday.", "I'm worried about the upcoming presentation."]
    t_base = ["Can you tell me more about what feels overwhelming?", "How has this stress been manifesting for you?", 
              "What are some of the thoughts that go through your mind?", "That sounds difficult. What have you tried so far?",
              "Let's explore that feeling of not being able to switch off.", "What does 'disturbed sleep' look like for you?",
              "It's good you recognized the exercise helped. What made it helpful?", "Focus can be challenging with a lot on your mind."]
    random.shuffle(p_base); random.shuffle(t_base)
    
    for i in range(num_turns):
        # Therapist
        therapist_text = t_base[i % len(t_base)]
        segments.append({"speaker": "Therapist", "text": therapist_text, "timestamp": format_timestamp_from_ticks(current_time_ticks)})
        current_time_ticks += random.randint(5, 20) * 10_000_000 # 5-20s
        
        # Patient
        patient_text = p_base[i % len(p_base)]
        segments.append({"speaker": "Patient", "text": patient_text, "timestamp": format_timestamp_from_ticks(current_time_ticks)})
        current_time_ticks += random.randint(10, 40) * 10_000_000 # 10-40s
    return segments

def generate_mock_sentiment_score_entries(transcript_sentences):
    """
    Generates List<SentimentScoreEntry> for Android from a flat transcript list.
    SentimentScoreEntry = {therapist_sentence, therapist_sentence_time, patient_sentence, patient_sentence_time, positive, neutral, negative}
    """
    sentiment_score_entries = []
    i = 0
    while i < len(transcript_sentences):
        therapist_sentence, therapist_time = None, None
        patient_sentence, patient_time = None, None
        sentiment = {"positive": 0.333, "neutral": 0.334, "negative": 0.333} # Default sentiment

        # Check for therapist sentence
        if transcript_sentences[i]["speaker"].upper() == "THERAPIST":
            therapist_sentence = transcript_sentences[i]["text"]
            therapist_time = transcript_sentences[i]["timestamp"]
            i += 1
        
        # Check for subsequent patient sentence (forms a turn)
        if i < len(transcript_sentences) and transcript_sentences[i]["speaker"].upper() == "PATIENT":
            patient_sentence = transcript_sentences[i]["text"]
            patient_time = transcript_sentences[i]["timestamp"]
            # Generate mock sentiment for this patient sentence
            pos, neu, neg = random.random(), random.random(), random.random()
            total = pos + neu + neg
            if total > 0:
                sentiment["positive"] = round(pos / total, 3)
                sentiment["neutral"] = round(neu / total, 3)
                sentiment["negative"] = round(1.0 - sentiment["positive"] - sentiment["neutral"], 3) # Ensure sum to 1
            i += 1
        elif therapist_sentence is None and i < len(transcript_sentences): # Patient spoke first in this segment or malformed
             if transcript_sentences[i]["speaker"].upper() == "PATIENT": # Patient only turn
                patient_sentence = transcript_sentences[i]["text"]
                patient_time = transcript_sentences[i]["timestamp"]
                pos, neu, neg = random.random(), random.random(), random.random(); total = pos + neu + neg
                if total > 0: sentiment = {"positive":round(pos/total,3), "neutral":round(neu/total,3), "negative":round(1.0-round(pos/total,3)-round(neu/total,3),3)}
                i+=1
             else: # Not therapist or patient, skip
                i+=1


        if therapist_sentence or patient_sentence: # Only add if there was some speech
            sentiment_score_entries.append({
                "therapist_sentence": therapist_sentence,
                "therapist_sentence_time": therapist_time,
                "patient_sentence": patient_sentence,
                "patient_sentence_time": patient_time,
                **sentiment # Unpack positive, neutral, negative
            })
        elif i >= len(transcript_sentences) and not (therapist_sentence or patient_sentence): # End of list and no data
            break
            
    return sentiment_score_entries

# --- Data Creation Functions ---
def create_user_item(number, user_type="patient"):
    uid = str(uuid.uuid4())
    email_val = f"{user_type}{number}@example.health"
    full_name_val = f"{user_type.capitalize()} {number} {'Doe' if user_type=='patient' else 'Smith'}"
    password_plain_val = f"{user_type.capitalize()}Pass{number}!" # For testing logins
    dob_offset_val = (20 if user_type == 'patient' else 30) + number * 2 # Vary DoB more
    
    return {
        "id": uid,
        "email": email_val,
        "password": hash_password(password_plain_val),
        "userFullName": full_name_val,
        "fullName": full_name_val, 
        "type": user_type.upper(), # PATIENT or THERAPIST
        "dateOfBirth": (datetime.now(timezone.utc) - timedelta(days=365 * dob_offset_val)).strftime("%d-%m-%Y"),
        "pictureUrl": f"https://i.pravatar.cc/150?u={email_val}"
    }

def seed_users(num_patients=5, num_therapists=5): # Changed to 5 therapists
    print("\n--- Seeding Users ---")
    created_users = {"patients": [], "therapists": []}
    for utype, count in [("patient", num_patients), ("therapist", num_therapists)]:
        for i in range(1, count + 1):
            user_data = create_user_item(i, utype)
            try:
                users_container.upsert_item(user_data)
                created_users[f"{utype}s"].append(user_data)
                print(f"  Upserted {utype}: {user_data['email']} (Password: {utype.capitalize()}Pass{i}!)")
            except cosmos_exceptions.CosmosHttpResponseError as e:
                print(f"  Error upserting {utype} {user_data['email']}: {e}")
    return created_users["patients"], created_users["therapists"]

def seed_sessions(therapists, patients):
    if not therapists or not patients:
        print("Cannot seed sessions without therapists and patients.")
        return
    if len(patients) < 2 : # Need at least 2 patients for the distribution logic
        print("Warning: Need at least 2 patients to ensure each therapist can have sessions with 2 distinct patients. Seeding may be limited.")


    print("\n--- Seeding Sessions ---")
    
    session_pairings = []
    for i in range(len(therapists)):
        therapist = therapists[i]
        # Ensure therapist gets two different patients if possible
        patient1_idx = (i * 2) % len(patients)
        patient2_idx = (i * 2 + 1) % len(patients)
        
        # If we run out of unique patients for the second slot due to small patient pool relative to therapists
        if patient1_idx == patient2_idx and len(patients) > 1:
             patient2_idx = (patient2_idx + 1) % len(patients) # Try next patient

        session_pairings.append({"therapist": therapist, "patient": patients[patient1_idx]})
        if patient1_idx != patient2_idx or len(patients) == 1 : # Add second session if patient is different or only one patient exists
            session_pairings.append({"therapist": therapist, "patient": patients[patient2_idx]})
    
    # Shuffle to randomize which session gets which state, or distribute states systematically
    # random.shuffle(session_pairings) # Optional shuffle for state assignment

    num_finalized = 6  # Aim for 6 finalized
    num_pending_review = len(session_pairings) - num_finalized # Remaining are pending review

    session_counter = 0
    for pairing in session_pairings:
        therapist = pairing["therapist"]
        patient = pairing["patient"]
        
        session_id = str(uuid.uuid4())
        session_date_dt = datetime.now(timezone.utc) - timedelta(days=random.randint(7, 180)) # Sessions up to ~6 months ago
        session_date_api_fmt = session_date_dt.strftime("%d-%m-%Y")
        session_date_db_fmt = session_date_dt.strftime("%d-%m-%Y") 
        uploaded_at_iso = (session_date_dt - timedelta(hours=random.randint(1,24))).isoformat() # Upload time
        
        # Determine session state
        is_finalized_session = session_counter < num_finalized
        
        header_doc = {
            "id": session_id,
            "sessionId": session_id, # id is PK for the item in its partition
            "therapist_id": therapist["id"],
            "therapist_name": therapist["userFullName"], # therapist_id is PK for session_headers_container
            "patient_id": patient["id"],
            "patient_name": patient["userFullName"],
            "treatment_date": session_date_db_fmt,
            "title": f"Therapy Session: {patient['userFullName']} ({session_date_api_fmt})",
            "summary_preview": f"Session on {session_date_api_fmt} focusing on {random.choice(['mood regulation', 'stress management', 'interpersonal skills'])}.",
            "overall_sentiment_positive": 0.0, "overall_sentiment_neutral": 1.0, "overall_sentiment_negative": 0.0, # Initial defaults
            "uploaded_at": uploaded_at_iso,
            "last_updated_at": uploaded_at_iso
        }

        # Base for processing_data_container (PK is 'id' = session_id)
        original_audio_format = random.choice(['m4a', 'wav', 'mp3'])
        processing_doc_base = {
            "id": session_id, "header_id": session_id, 
            "therapist_id": therapist["id"], "patient_id": patient["id"],
            "patient_name": patient["userFullName"], "session_date": session_date_db_fmt,
            "original_filename": f"session_audio_{session_id[:7]}.{original_audio_format}",
            "blob_storage_path": f"https://{os.getenv('AZURE_STORAGE_ACCOUNT_NAME','yourstgaccount')}.blob.core.windows.net/{config.AUDIO_UPLOAD_BLOB_CONTAINER_NAME}/{session_id}/audio.{original_audio_format}",
            "blob_container_name": config.AUDIO_UPLOAD_BLOB_CONTAINER_NAME, 
            "blob_name": f"{session_id}/audio.{original_audio_format}",
            "uploaded_at": uploaded_at_iso, 
            "summary_initial": f"Initial therapist summary for session with {patient['userFullName']} on {session_date_api_fmt}. Key topics: {random.choice(['anxiety triggers', 'coping strategies', 'recent progress'])}.",
            "generalNotes_initial": [f"Patient reported feeling {random.choice(['better', 'stressed', 'anxious'])} this week.", "Discussed homework from previous session.", f"Set new goal: {random.choice(['practice mindfulness daily', 'journaling', 'assertive communication'])}."],
            "timedNotes_initial": [
                {"timestamp": "0:02:30.123", "content": f"Patient mentioned {random.choice(['a difficult conversation', 'a recent success', 'a challenging situation'])}."},
                {"timestamp": "0:10:05.500", "content": f"Explored feelings of {random.choice(['frustration', 'happiness', 'uncertainty'])} related to the event."}
            ],
        }

        if is_finalized_session:
            header_doc["status"] = "FINALIZED"; header_doc["finalized_session_details_id"] = session_id
            finalized_timestamp = (datetime.fromisoformat(uploaded_at_iso) + timedelta(days=random.randint(1,5), hours=random.randint(1,10))).isoformat()
            header_doc["last_updated_at"] = finalized_timestamp

            # For finalized sessions, create content for session_details_container
            # This includes the structured `sentiment_scores`
            # Assume therapist edited the transcript, so use `final_transcript_edited_payload` as source
            mock_stt_transcript = generate_mock_transcript_sentences(num_turns=random.randint(5,8)) # Original STT
            # Simulate therapist edits (can be same as STT for seed simplicity, or minor changes)
            final_edited_transcript_for_sentiment = mock_stt_transcript 
            
            # Generate SentimentScoreEntry list for Android
            sentiment_score_entries_for_android = generate_mock_sentiment_score_entries(final_edited_transcript_for_sentiment)
            
            # Calculate overall sentiment for the header based on generated sentiment_score_entries
            patient_sentiments = [s for s in sentiment_score_entries_for_android if s["patient_sentence"]]
            if patient_sentiments:
                avg_pos = sum(s['positive'] for s in patient_sentiments) / len(patient_sentiments)
                avg_neu = sum(s['neutral'] for s in patient_sentiments) / len(patient_sentiments)
                avg_neg = sum(s['negative'] for s in patient_sentiments) / len(patient_sentiments)
                # Normalize
                total_avg_sent = avg_pos + avg_neu + avg_neg
                if total_avg_sent > 0:
                    header_doc["overall_sentiment_positive"] = round(avg_pos / total_avg_sent, 3)
                    header_doc["overall_sentiment_neutral"] = round(avg_neu / total_avg_sent, 3)
                    header_doc["overall_sentiment_negative"] = round(1.0 - header_doc["overall_sentiment_positive"] - header_doc["overall_sentiment_neutral"], 3)
                else: # Default if all zero
                     header_doc["overall_sentiment_positive"], header_doc["overall_sentiment_neutral"], header_doc["overall_sentiment_negative"] = 0.0, 1.0, 0.0
            else: # No patient sentences to analyze sentiment from
                 header_doc["overall_sentiment_positive"], header_doc["overall_sentiment_neutral"], header_doc["overall_sentiment_negative"] = 0.0, 1.0, 0.0


            # Document for session_details_container (PK is 'id' = session_id)
            details_doc = {
                "id": session_id, "sessionId": session_id,
                "therapist_id": therapist["id"], "therapist_name": therapist["userFullName"], "therapist_email": therapist["email"],
                "patient_id": patient["id"], "patient_name": patient["userFullName"], "patient_email": patient["email"],
                "patient_date_of_birth": patient.get("dateOfBirth"),
                "treatment_date": session_date_db_fmt, 
                "summary": processing_doc_base["summary_initial"] + f" Session concluded with a plan for patient to track {random.choice(['mood fluctuations', 'stress triggers'])}.",
                "timed_notes": processing_doc_base["timedNotes_initial"],
                "generalNotes": processing_doc_base["generalNotes_initial"],
                "positive": header_doc["overall_sentiment_positive"], # Overall scores
                "neutral": header_doc["overall_sentiment_neutral"],
                "negative": header_doc["overall_sentiment_negative"],
                "sentiment_scores": sentiment_score_entries_for_android, # Structured for Android
                "finalized_at_timestamp": finalized_timestamp,
                # "final_edited_transcript_segments": final_edited_transcript_for_sentiment, # Optional: if server needs the flat edited list too
            }
            try:
                session_headers_container.upsert_item(header_doc)
                session_details_container.upsert_item(details_doc)
                # Archive the processing item
                archived_processing_doc = {
                    **processing_doc_base, "status": "ARCHIVED_FINALIZED",
                    "transcript_processed": mock_stt_transcript, # Original STT
                    "therapist_speech_stt": " ".join([s["text"] for s in mock_stt_transcript if s["speaker"]=="Therapist"]),
                    "patient_speech_stt": " ".join([s["text"] for s in mock_stt_transcript if s["speaker"]=="Patient"]),
                    "stt_processed_at": (datetime.fromisoformat(uploaded_at_iso) + timedelta(minutes=random.randint(10,30))).isoformat(),
                    "final_transcript_edited_payload": final_edited_transcript_for_sentiment, # Therapist's final edit
                    "therapist_final_edit_at": finalized_timestamp, # Time of final edit
                    "archived_at": datetime.now(timezone.utc).isoformat()
                }
                session_processing_data_container.upsert_item(archived_processing_doc)
                print(f"  Created FINALIZED session: {session_id} (T: {therapist['email']}, P: {patient['email']})")
            except Exception as e: print(f"  Error creating FINALIZED session {session_id}: {e}")
        
        else: # Session is "COMPLETED_PENDING_REVIEW"
            header_doc["status"] = "COMPLETED_PENDING_REVIEW"; header_doc["processing_id_link"] = session_id
            stt_processed_time = (datetime.fromisoformat(uploaded_at_iso) + timedelta(minutes=random.randint(10,45))).isoformat()
            header_doc["last_updated_at"] = stt_processed_time
            
            # Generate raw STT output (flat list) for therapist to edit
            raw_stt_transcript_sentences = generate_mock_transcript_sentences(num_turns=random.randint(6,10))
            
            processing_doc_for_review = {
                **processing_doc_base, 
                "status": "COMPLETED_PENDING_REVIEW",
                "transcript_processed": raw_stt_transcript_sentences, # This is List<TranscriptSentenceResponse>
                "therapist_speech_stt": " ".join([s["text"] for s in raw_stt_transcript_sentences if s["speaker"]=="Therapist"]),
                "patient_speech_stt": " ".join([s["text"] for s in raw_stt_transcript_sentences if s["speaker"]=="Patient"]),
                "stt_processed_at": stt_processed_time
            }
            try:
                session_headers_container.upsert_item(header_doc)
                session_processing_data_container.upsert_item(processing_doc_for_review)
                print(f"  Created PENDING_REVIEW session: {session_id} (T: {therapist['email']}, P: {patient['email']})")
            except Exception as e: print(f"  Error creating PENDING_REVIEW session {session_id}: {e}")
            
        session_counter += 1

def main():
    confirm = input(f"This script will ADD/UPDATE data in Cosmos DB '{COSMOS_DATABASE_NAME}'. THIS CAN BE DESTRUCTIVE IF IDs COLLIDE. Are you sure? (yes/no): ")
    if confirm.lower() != 'yes':
        print("Seeding cancelled.")
        return

    seeded_patients, seeded_therapists = seed_users(num_patients=5, num_therapists=5)
    seed_sessions(seeded_therapists, seeded_patients)

    print("\n--- Database Seeding Attempt Complete ---")
    print("Please verify data in Azure Portal Data Explorer.")
    print("Passwords for seeded users are 'PatientPassX!' or 'TherapistPassX!' (e.g., PatientPass1!, TherapistPass1!).")

if __name__ == "__main__":
    main()
import requests
import json
import time
import os
import uuid
from datetime import datetime, timedelta, timezone

BASE_URL = "http://localhost:8000"  # Adjust if your host port is different
SAMPLE_AUDIO_FILE_PATH = "converted_audio.wav" # Place this file next to the script

# --- Helper Functions ---
def print_json(data, title="Response JSON"):
    print(f"\n--- {title} ---")
    try:
        print(json.dumps(data, indent=2, ensure_ascii=False))
    except TypeError:
        print(data) # If not json serializable (e.g. raw text)
    print("--- End ---")

def get_headers(token=None):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    return headers

# --- Test Variables ---
therapist_email = "olivia.hayes1@example.health" # TODO: CHECK SEED DATA \ DATABASE FOR THIS EMAIL - emails are random!!!
password = "6!'DA;ozi5j2"
patient_email_for_search = "jordan.white1@example.health" # TODO: CHECK SEED DATA \ DATABASE FOR THIS EMAIL - emails are random!!!
patient_email_for_search2 = "jamie.davis2@example.health" # TODO: CHECK SEED DATA \ DATABASE FOR THIS EMAIL - emails are random!!!

therapist_jwt_token = None
therapist_user_id = None
therapist_full_name = None

patient_jwt_token = None
patient_user_id = None
patient_full_name = None
patient_date_of_birth = None

# To store IDs created during the test
created_session_id = None # This will be the session_id of the uploaded session
pending_review_session_id = None # To pick one from /data/pending

# --- Test Functions ---

def test_01_therapist_login():
    global therapist_jwt_token, therapist_user_id, therapist_full_name
    print("\n>>> Testing Therapist Login...")
    payload = {"email": therapist_email, "password": password}
    response = requests.post(f"{BASE_URL}/auth/login", headers=get_headers(), json=payload)
    print(f"Login Status: {response.status_code}")
    assert response.status_code == 200
    data = response.json()
    print_json(data, "Therapist Login Response")
    therapist_jwt_token = data.get("token")
    therapist_user_id = data.get("userId")
    therapist_full_name = data.get("userFullName")
    assert therapist_jwt_token
    assert therapist_user_id
    print("Therapist Login Successful.")

def test_02_patient_login():
    # Find a patient from the seed to log in with
    # For simplicity, using a known seeded patient email directly
    global patient_jwt_token, patient_user_id, patient_full_name, patient_date_of_birth
    print(f"\n>>> Testing Patient Login ({patient_email_for_search2})...")
    payload = {"email": patient_email_for_search2, "password": password}
    response = requests.post(f"{BASE_URL}/auth/login", headers=get_headers(), json=payload)
    print(f"Login Status: {response.status_code}")
    assert response.status_code == 200
    data = response.json()
    print_json(data, "Patient Login Response")
    patient_jwt_token = data.get("token")
    patient_user_id = data.get("userId")
    patient_full_name = data.get("userFullName")
    patient_date_of_birth = data.get("dateOfBirth") # Expected format: YYYY-MM-DD
    assert patient_jwt_token
    assert patient_user_id
    print("Patient Login Successful.")


def test_03_register_device_therapist():
    print("\n>>> Testing Register Device (Therapist)...")
    if not therapist_jwt_token or not therapist_user_id:
        print("Skipping: Therapist not logged in.")
        return
    
    # This FCM token is fake but structurally plausible
    fake_fcm_token = f"fake_fcm_token_for_therapist_{uuid.uuid4()}"
    payload = {
        "token": fake_fcm_token,
        "platform": "ANDROID_TEST_SCRIPT",
        "user_id": therapist_user_id,
        "user_type": "THERAPIST"
    }
    response = requests.post(f"{BASE_URL}/devices/register",
                             headers=get_headers(therapist_jwt_token),
                             json=payload)
    print(f"Register Device Status: {response.status_code}")
    assert response.status_code == 204
    print("Therapist Device Registration endpoint hit successfully.")

def test_04_therapist_search_profiles():
    print("\n>>> Testing Therapist Search Profiles...")
    if not therapist_jwt_token:
        print("Skipping: Therapist not logged in.")
        return
    
    # Search for a patient name known from seed data, or part of it
    search_query = "Patient 1 Doe" # Adjust if seed creates different names
    if patient_full_name: # Or use a logged-in patient's name for a more dynamic test
        search_query = patient_full_name.split(" ")[0] # Search by first name

    response = requests.get(f"{BASE_URL}/profiles/search", headers=get_headers(therapist_jwt_token), params={"query": search_query})
    print(f"Search Profiles Status: {response.status_code}")
    assert response.status_code == 200
    data = response.json()
    print_json(data, f"Search Profiles Response for query '{search_query}'")
    assert isinstance(data, list)
    if data: # Check if any profile was found
        print(f"Found {len(data)} profile(s). First profile ID: {data[0].get('id')}")
    else:
        print(f"No profiles found for query '{search_query}'. This might be okay if seed data doesn't match.")
    print("Therapist Search Profiles Successful (or no results if query didn't match seed).")


def test_05_therapist_get_own_profile():
    print("\n>>> Testing Therapist Get Own Profile...")
    if not therapist_jwt_token:
        print("Skipping: Therapist not logged in.")
        return
    response = requests.get(f"{BASE_URL}/profiles/me", headers=get_headers(therapist_jwt_token))
    print(f"Get Own Profile Status: {response.status_code}")
    assert response.status_code == 200
    data = response.json()
    print_json(data, "Therapist Own Profile Response")
    assert data.get("id") == therapist_user_id
    print("Therapist Get Own Profile Successful.")

def test_06_patient_get_own_profile():
    print("\n>>> Testing Patient Get Own Profile...")
    if not patient_jwt_token:
        print("Skipping: Patient not logged in.")
        return
    response = requests.get(f"{BASE_URL}/profiles/me", headers=get_headers(patient_jwt_token))
    print(f"Get Own Profile Status: {response.status_code}")
    assert response.status_code == 200
    data = response.json()
    print_json(data, "Patient Own Profile Response")
    assert data.get("id") == patient_user_id
    print("Patient Get Own Profile Successful.")


def test_07_upload_session_audio():
    global created_session_id
    print("\n>>> Testing Upload Audio Session...")
    if not therapist_jwt_token or not patient_user_id or not therapist_user_id:
        print("Skipping: Therapist or Patient details missing.")
        return
    if not os.path.exists(SAMPLE_AUDIO_FILE_PATH):
        print(f"Skipping: Sample audio file '{SAMPLE_AUDIO_FILE_PATH}' not found.")
        assert False, f"Sample audio file '{SAMPLE_AUDIO_FILE_PATH}' is required for this test."
        return

    # Construct metadata similar to what Android client sends
    # Android client sends patient and therapist data as JSON strings within the main metadata JSON.
    therapist_meta_details = {
        "id": therapist_user_id,
        "name": therapist_full_name, # Assuming therapist_full_name is available
        "email": therapist_email
    }
    patient_meta_details = {
        "id": patient_user_id, # Using the logged-in patient for this session
        "name": patient_full_name, 
        "email": patient_email_for_search, # Or the actual logged-in patient's email
        "date_of_birth": patient_date_of_birth # Format: YYYY-MM-DD
    }

    metadata = {
        "therapist": json.dumps(therapist_meta_details), # Serialized JSON string
        "patient": json.dumps(patient_meta_details),     # Serialized JSON string
        "session_date": datetime.now(timezone.utc).strftime("%d-%m-%Y"), # dd-MM-yyyy format
        "summary": "This is a test session summary from the Python script.",
        "generalNotes": [
            {"content": "Test general note 1."},
            {"content": "Another general test note."}
        ],
        "timedNotes": [
            {"timestamp": "00:01:30.123", "content": "Test timed note at 1m30s."},
            {"timestamp": "00:05:00.000", "content": "Another timed note."}
        ]
    }
    
    files = {
        'audio_file': (os.path.basename(SAMPLE_AUDIO_FILE_PATH), open(SAMPLE_AUDIO_FILE_PATH, 'rb'), 'audio/m4a'), # Adjust content type if needed
        'metadata': (None, json.dumps(metadata), 'application/json') # Metadata as a separate part
    }
    
    # Note: `requests` library sends multipart/form-data when `files` param is used.
    # No need to explicitly set Content-Type for the main request, requests handles it.
    # However, the Authorization header is still needed.
    upload_headers = {"Authorization": f"Bearer {therapist_jwt_token}"}

    response = requests.post(f"{BASE_URL}/sessions/upload", headers=upload_headers, files=files)
    
    print(f"Upload Session Status: {response.status_code}")
    print_json(response.json() if response.content else response.text, "Upload Session Response")
    assert response.status_code == 202 # Expecting 202 Accepted
    data = response.json()
    created_session_id = data.get("session_id")
    assert created_session_id
    print(f"Session Upload Accepted. Session ID: {created_session_id}. Waiting for STT processing...")

    # Wait for Celery STT task (adjust time as needed for your 45min file estimate, this is for a short sample)
    # For a real 45-min file, this wait needs to be much longer (e.g., 15-30 mins)
    # Or implement polling for status for a more robust test.
    # For this script with a SMALL sample_audio.m4a, 60-120 seconds might be enough.
    processing_time_seconds = 180 
    print(f"Waiting {processing_time_seconds} seconds for STT processing of '{created_session_id}'...")
    time.sleep(processing_time_seconds)
    print("STT processing wait finished.")


def test_08_therapist_get_pending_data():
    global pending_review_session_id
    print("\n>>> Testing Therapist Get Pending Data...")
    if not therapist_jwt_token:
        print("Skipping: Therapist not logged in.")
        return

    response = requests.get(f"{BASE_URL}/data/pending", headers=get_headers(therapist_jwt_token))
    print(f"Get Pending Data Status: {response.status_code}")
    assert response.status_code == 200
    data = response.json()
    print_json(data, "Pending Data Response")
    assert isinstance(data, list)
    
    found_uploaded_session = False
    if data:
        print(f"Found {len(data)} pending item(s).")
        for item in data:
            if item.get("id") == created_session_id:
                pending_review_session_id = created_session_id
                found_uploaded_session = True
                print(f"Uploaded session {created_session_id} is in pending review list.")
                break
        if not found_uploaded_session and data: # Pick any if uploaded one not found (e.g. STT failed)
            pending_review_session_id = data[0].get("id")
            print(f"Uploaded session not found in pending, using first available: {pending_review_session_id}")
        elif not data:
            print("No pending items found. Cannot proceed with transcript editing tests.")
    else:
        print("No pending items found. This might indicate STT failure for the uploaded session or no other pending items.")
    
    assert pending_review_session_id is not None, "Could not find any session pending review to test editing."
    print("Therapist Get Pending Data Successful.")


def test_09_therapist_get_transcript_for_editing():
    print("\n>>> Testing Therapist Get Transcript for Editing...")
    if not therapist_jwt_token or not pending_review_session_id:
        print("Skipping: Therapist not logged in or no pending session ID.")
        return

    response = requests.get(f"{BASE_URL}/data/transcript/{pending_review_session_id}", headers=get_headers(therapist_jwt_token))
    print(f"Get Transcript Detail Status: {response.status_code}")
    assert response.status_code == 200
    data = response.json()
    print_json(data, f"Transcript Detail for Editing (ID: {pending_review_session_id})")
    assert data.get("transcript") is not None
    assert data.get("patientName") is not None
    print("Therapist Get Transcript Detail Successful.")
    return data.get("transcript", []) # Return transcript for next step


def test_10_therapist_submit_edited_transcript(original_transcript):
    print("\n>>> Testing Therapist Submit Edited Transcript...")
    if not therapist_jwt_token or not pending_review_session_id:
        print("Skipping: Therapist not logged in or no pending session ID.")
        return
    if not original_transcript:
        print("Skipping: No original transcript to edit.")
        return

    edited_transcript = []
    for i, segment in enumerate(original_transcript):
        new_segment = segment.copy()
        new_segment["text"] = f"(Edited {i+1}) " + segment["text"]
        if i % 3 == 0: # Swap speaker for a few segments
            new_segment["speaker"] = "Patient" if segment["speaker"] == "Therapist" else "Therapist"
        edited_transcript.append(new_segment)
    
    if not edited_transcript: # Ensure we have something to submit
        edited_transcript.append({"speaker": "Therapist", "text": "Manually added edited segment.", "timestamp": "00:00:01.000"})

    print_json(edited_transcript, "Submitting Edited Transcript Payload")
    response = requests.put(f"{BASE_URL}/data/transcript/{pending_review_session_id}", headers=get_headers(therapist_jwt_token), json=edited_transcript)
    print(f"Submit Edited Transcript Status: {response.status_code}")
    print_json(response.json() if response.content else response.text, "Submit Edited Transcript Response")
    assert response.status_code == 202 # Accepted for finalization
    
    print(f"Edited Transcript Submitted for {pending_review_session_id}. Waiting for finalization...")
    # Wait for finalization Celery task
    finalization_wait_seconds = 30 # Adjust if sentiment analysis + DB writes take longer
    print(f"Waiting {finalization_wait_seconds} seconds for finalization...")
    time.sleep(finalization_wait_seconds)
    print("Finalization wait finished.")


def test_11_therapist_get_finalized_session_details():
    print("\n>>> Testing Therapist Get Finalized Session Details...")
    if not therapist_jwt_token or not pending_review_session_id: # Use the ID of the session we just edited
        print("Skipping: Therapist not logged in or no session ID from previous test.")
        return

    response = requests.get(f"{BASE_URL}/sessions/{pending_review_session_id}/details", headers=get_headers(therapist_jwt_token))
    print(f"Get Finalized Session Details Status: {response.status_code}")
    if response.status_code == 404:
        print(f"Session {pending_review_session_id} not found in finalized details. It might still be processing or STT/Finalization failed.")
        # This might not be a hard assert if delays are expected, but for test flow, we expect it.
    assert response.status_code == 200
    data = response.json()
    print_json(data, f"Finalized Session Details (ID: {pending_review_session_id})")
    assert data.get("sessionId") == pending_review_session_id
    assert data.get("sentiment_scores") is not None
    # Check if one of the texts contains "(Edited)"
    edited_found = False
    for turn in data.get("sentiment_scores", []):
        if (turn.get("therapist_sentence") and "(Edited" in turn.get("therapist_sentence")) or \
           (turn.get("patient_sentence") and "(Edited" in turn.get("patient_sentence")):
            edited_found = True
            break
    assert edited_found, "Submitted edits not found in finalized session details."
    print("Therapist Get Finalized Session Details Successful, edits confirmed.")


def test_12_patient_get_own_sessions():
    print("\n>>> Testing Patient Get Own Sessions...")
    if not patient_jwt_token or not patient_user_id:
        print("Skipping: Patient not logged in.")
        return
    
    response = requests.get(f"{BASE_URL}/sessions/me", headers=get_headers(patient_jwt_token))
    print(f"Patient Get Own Sessions Status: {response.status_code}")
    assert response.status_code == 200
    data = response.json()
    print_json(data, "Patient Own Sessions Response")
    assert isinstance(data, list)
    if data:
        print(f"Patient {patient_user_id} has {len(data)} finalized session(s).")
        # Verify if the session we just finalized (if it was for this patient) appears here
        session_found_for_patient = any(s.get("id") == pending_review_session_id and s.get("patientId") == patient_user_id for s in data)
        if pending_review_session_id and session_found_for_patient: # Check if the session was for the logged in patient
             print(f"Session {pending_review_session_id} is listed for patient {patient_user_id}.")
        elif pending_review_session_id:
             print(f"Session {pending_review_session_id} was finalized but might not belong to logged in patient {patient_user_id} or check seed logic.")
    else:
        print(f"Patient {patient_user_id} has no finalized sessions listed.")
    print("Patient Get Own Sessions Successful.")


def test_13_therapist_search_sessions():
    print("\n>>> Testing Therapist Search Sessions...")
    if not therapist_jwt_token:
        print("Skipping: Therapist not logged in.")
        return
    
    # Search for a term that should exist in one of the seeded/created summaries
    search_query = "test session summary" # From our uploaded session
    if pending_review_session_id: # Or search by part of patient name of the session we processed
        # This requires fetching the session header again to get patient name if not stored globally
        # For simplicity, using a generic query or a known patient name from seed.
        search_query = "Patient" # Should match some seeded patients

    response = requests.get(f"{BASE_URL}/sessions/search", headers=get_headers(therapist_jwt_token), params={"query": search_query})
    print(f"Search Sessions Status: {response.status_code}")
    assert response.status_code == 200
    data = response.json()
    print_json(data, f"Search Sessions Response for query '{search_query}'")
    assert isinstance(data, list)
    print(f"Found {len(data)} session(s) matching query '{search_query}'.")
    print("Therapist Search Sessions Successful.")

def test_14_unregister_device_therapist():
    print("\n>>> Testing Unregister Device (Therapist)...")
    if not therapist_jwt_token or not therapist_user_id:
        print("Skipping: Therapist not logged in.")
        return
    
    response = requests.post(f"{BASE_URL}/devices/unregister/{therapist_user_id}", headers=get_headers(therapist_jwt_token))
    print(f"Unregister Device Status: {response.status_code}")
    assert response.status_code == 204
    print("Therapist Device Unregistration endpoint hit successfully.")


def run_all_tests():
    try:
        # Auth
        test_01_therapist_login()
        test_02_patient_login()
        
        # Device Management (simple checks, actual FCM not tested here)
        test_03_register_device_therapist()
        
        # Profiles
        test_04_therapist_search_profiles()
        test_05_therapist_get_own_profile()
        test_06_patient_get_own_profile()
        
        # Core Session Flow
        test_07_upload_session_audio() # This creates created_session_id and waits
        
        # Inbox and Editing Flow
        test_08_therapist_get_pending_data() # This sets pending_review_session_id
        original_transcript = test_09_therapist_get_transcript_for_editing()
        if pending_review_session_id and original_transcript is not None : # Only proceed if we have a session to edit
            test_10_therapist_submit_edited_transcript(original_transcript) # Waits for finalization
            test_11_therapist_get_finalized_session_details()
        else:
            print("\nSKIPPING transcript editing and finalization tests due to no pending session ID or transcript.")

        # Session Listing
        test_12_patient_get_own_sessions()
        test_13_therapist_search_sessions()

        # Cleanup / Final Device
        test_14_unregister_device_therapist()

        print("\n\n✅✅✅ ALL AVAILABLE TESTS COMPLETED SUCCESSFULLY! ✅✅✅")

    except AssertionError as e:
        print(f"\n❌❌❌ TEST FAILED: {e} ❌❌❌")
    except Exception as e:
        print(f"\n🔥🔥🔥 AN UNEXPECTED ERROR OCCURRED: {e} 🔥🔥🔥")
        import traceback
        traceback.print_exc()

if __name__ == "__main__":
    if not os.path.exists(SAMPLE_AUDIO_FILE_PATH):
        print(f"ERROR: Please create a sample audio file named '{SAMPLE_AUDIO_FILE_PATH}' in the same directory as this script.")
        print("A small, short .m4a or .wav file will do for testing the upload mechanism.")
    else:
        run_all_tests()
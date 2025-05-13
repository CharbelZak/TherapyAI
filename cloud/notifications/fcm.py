#notification/fcm.py

from google.oauth2 import service_account
import google.auth.transport.requests
import requests
import json
import os

def send_fcm_notification(device_token, payload):
    PROJECT_ID = os.getenv("FIREBASE_PROJECT_ID")
    SERVICE_ACCOUNT_FILE = os.getenv("GOOGLE_APPLICATION_CREDENTIALS")

    if not SERVICE_ACCOUNT_FILE or not PROJECT_ID:
        print("[FCM ERROR] Missing required environment variables.")
        return None

    # Authenticate
    credentials = service_account.Credentials.from_service_account_file(
        SERVICE_ACCOUNT_FILE,
        scopes=["https://www.googleapis.com/auth/firebase.messaging"]
    )
    auth_req = google.auth.transport.requests.Request()
    credentials.refresh(auth_req)
    access_token = credentials.token

    url = f"https://fcm.googleapis.com/v1/projects/{PROJECT_ID}/messages:send"
    headers = {
        "Authorization": f"Bearer {access_token}",
        "Content-Type": "application/json; UTF-8"
    }

    body = {
        "message": {
            "token": device_token,
            "data": {k: str(v) for k, v in payload.items()}  # <-- fix here
        }
    }

    try:
        response = requests.post(url, headers=headers, json=body)
        response.raise_for_status()
        return response.json()
    except requests.exceptions.RequestException as e:
        print(f"[FCM ERROR] {e}")
        return None



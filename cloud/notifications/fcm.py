#notification/fcm.py

from google.oauth2 import service_account
import google.auth.transport.requests
import requests
import json
import os
import logging

logger = logging.getLogger(__name__)

def send_fcm_notification(project_id: str, service_account_file: str, device_token: str, title: str, body: str, data_payload: dict = None):
    """
    Sends an FCM notification using the HTTP v1 API and a service account.
    """
    if not service_account_file or not project_id:
        logger.error("[FCM V1 ERROR] Missing Firebase Project ID or Service Account File path.")
        return None
    if not device_token:
        logger.error("[FCM V1 ERROR] Device token is missing.")
        return None

    try:
        credentials = service_account.Credentials.from_service_account_file(
            service_account_file,
            scopes=["https://www.googleapis.com/auth/firebase.messaging"]
        )
        auth_req = google.auth.transport.requests.Request()
        credentials.refresh(auth_req) # Get OAuth2 access token
        access_token = credentials.token

        url = f"https://fcm.googleapis.com/v1/projects/{project_id}/messages:send"
        headers = {
            "Authorization": f"Bearer {access_token}",
            "Content-Type": "application/json; UTF-8"
        }

        message_body = {
            "message": {
                "token": device_token,
                "notification": { # For display message
                    "title": title,
                    "body": body,
                },
                # Data payload is always sent, app decides if/how to use it when in foreground/background
                "data": {str(k): str(v) for k, v in data_payload.items()} if data_payload else {}
            }
        }

        response = requests.post(url, headers=headers, data=json.dumps(message_body)) # Use data=json.dumps for requests library
        response.raise_for_status() # Raises HTTPError for bad responses (4xx or 5xx)
        
        logger.info(f"[FCM V1 SUCCESS] Notification sent to token {device_token[:20]}... Response: {response.status_code}")
        return response.json()
    except FileNotFoundError:
        logger.error(f"[FCM V1 ERROR] Service account file not found at: {service_account_file}")
        return None
    except Exception as e:
        logger.error(f"[FCM V1 ERROR] Failed to send FCM notification: {e}", exc_info=True)
        if hasattr(e, 'response') and e.response is not None:
            logger.error(f"[FCM V1 ERROR] Response content: {e.response.text}")
        return None



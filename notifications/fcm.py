import requests
import os

def send_fcm_notification(device_token, payload):
    """
    Sends a Firebase Cloud Messaging (FCM) data message to a device.

    :param device_token: FCM registration token of the target device.
    :param payload: Dictionary representing the data payload.
    :return: Response object or error message
    """
    FCM_SERVER_KEY = os.getenv("FCM_SERVER_KEY")  # Make sure this is set in your environment
    if not FCM_SERVER_KEY:
        raise EnvironmentError("FCM_SERVER_KEY is not set in environment variables")

    url = "https://api.myRealTherapyUrl.com/fcm/send"
    headers = {
        "Authorization": f"key={FCM_SERVER_KEY}",
        "Content-Type": "application/json"
    }

    body = {
        "to": device_token,
        "data": payload  # Note: This is a Data Message
    }

    try:
        response = requests.post(url, headers=headers, json=body)
        response.raise_for_status()
        return response.json()
    except requests.exceptions.RequestException as e:
        print(f"[FCM ERROR] Failed to send notification: {str(e)}")
        return None

# app.py
from flask import Flask
from flask_jwt_extended import JWTManager
from datetime import timedelta

# Import your blueprints
from auth.routes import auth_bp, refresh_bp
from profiles.routes import profiles_bp
from sessions.routes import sessions_bp
from devices.routes import devices_bp
from data.routes import data_bp
import os
from celery_app import celery, init_celery
import json


# Import centralized config
import config


firebase_secret_path = '/app/secrets/firebase_service_account.json'
if not os.path.exists(firebase_secret_path):
    firebase_json_content_str = os.getenv("FIREBASE_SERVICE_ACCOUNT_JSON_CONTENT")
    if firebase_json_content_str:
        try:
            # Ensure the directory exists
            os.makedirs(os.path.dirname(firebase_secret_path), exist_ok=True)
            # Attempt to parse to validate JSON and then write
            parsed_json = json.loads(firebase_json_content_str)
            with open(firebase_secret_path, 'w') as f:
                json.dump(parsed_json, f)
            print(f"Successfully wrote FIREBASE_SERVICE_ACCOUNT_JSON_CONTENT to {firebase_secret_path}")
        except json.JSONDecodeError:
            print(f"ERROR: FIREBASE_SERVICE_ACCOUNT_JSON_CONTENT is not valid JSON.")
        except Exception as e:
            print(f"ERROR: Could not write FIREBASE_SERVICE_ACCOUNT_JSON_CONTENT: {e}")
    else:
        print("Warning: FIREBASE_SERVICE_ACCOUNT_JSON_CONTENT environment variable not set.")

# Initialize Flask App
app = Flask(__name__)

# Load Configurations from config.py
app.config["SECRET_KEY"] = config.SECRET_KEY
app.config["JWT_SECRET_KEY"] = config.JWT_SECRET_KEY
app.config["JWT_TOKEN_LOCATION"] = config.JWT_TOKEN_LOCATION
app.config["JWT_ACCESS_TOKEN_EXPIRES"] = timedelta(minutes=config.JWT_ACCESS_TOKEN_EXPIRES_MINUTES)
app.config["JWT_REFRESH_TOKEN_EXPIRES"] = timedelta(days=config.JWT_REFRESH_TOKEN_EXPIRES_DAYS)

# Initialize JWT Manager
jwt = JWTManager(app)

init_celery(app)


# Register Blueprints
app.register_blueprint(auth_bp, url_prefix="/auth")
app.register_blueprint(refresh_bp, url_prefix="/auth")
app.register_blueprint(profiles_bp, url_prefix="/profiles")
app.register_blueprint(sessions_bp, url_prefix="/sessions")
app.register_blueprint(data_bp, url_prefix="/data")
app.register_blueprint(devices_bp, url_prefix="/devices")

# Remove from sessions import init_app as init_sessions if not used
# from sessions import init_app as init_sessions
# init_sessions(app) # Only if sessions/__init__.py has a meaningful init_app

if __name__ == '__main__':
    # For local development, Gunicorn is preferred for production
    app.run(debug=config.FLASK_DEBUG.lower() == "true", host="0.0.0.0", port=config.FLASK_PORT)
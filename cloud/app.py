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


# Import centralized config
import config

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
    app.run(debug=os.getenv("FLASK_DEBUG", "false").lower() == "true", host="0.0.0.0", port=int(os.getenv("PORT", 5000)))
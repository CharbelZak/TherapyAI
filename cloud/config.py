# config.py
import os
from dotenv import load_dotenv

load_dotenv()

# Flask Core Config
SECRET_KEY = os.getenv("FLASK_SECRET_KEY", os.urandom(24)) # For Flask session, CSRF, etc.

# JWT Configuration
JWT_SECRET_KEY = os.getenv("JWT_SECRET_KEY") # Crucial for JWT signing
JWT_TOKEN_LOCATION = ["headers"]
JWT_ACCESS_TOKEN_EXPIRES_MINUTES = int(os.getenv("JWT_ACCESS_TOKEN_EXPIRES_MINUTES", 30))
JWT_REFRESH_TOKEN_EXPIRES_DAYS = int(os.getenv("JWT_REFRESH_TOKEN_EXPIRES_DAYS", 1))

# Azure Cosmos DB
COSMOS_URI = os.getenv("COSMOS_URI")
COSMOS_KEY = os.getenv("COSMOS_KEY")
COSMOS_DATABASE_NAME = "therapydb" # Consistent DB name

# Azure Cognitive Services - Speech
SPEECH_KEY = os.getenv("SPEECH_KEY")
SPEECH_REGION = os.getenv("SPEECH_REGION")
SPEECH_RECOGNITION_LANGUAGE = "he-IL"
SPEECH_DIARIZATION_ENABLED = True
SPEECH_AUDIO_CHANNEL_COUNT = "2" # Assuming stereo for diarization
SPEECH_SEPARATE_RECOGNITION_PER_CHANNEL = True

# Azure Cognitive Services - Text Analytics (Language)
TEXT_ANALYTICS_KEY = os.getenv("TEXT_ANALYTICS_KEY") # Renamed for clarity
TEXT_ANALYTICS_ENDPOINT = os.getenv("TEXT_ANALYTICS_ENDPOINT")
TEXT_ANALYTICS_DEFAULT_LANGUAGE = "he"

# Azure Storage (for async audio processing)
AZURE_STORAGE_CONNECTION_STRING = os.getenv("AZURE_STORAGE_CONNECTION_STRING")
AUDIO_UPLOAD_BLOB_CONTAINER_NAME = os.getenv("AUDIO_UPLOAD_BLOB_CONTAINER_NAME", "audio-uploads")


REDIS_HOST = os.getenv("REDIS_HOST", "localhost") # e.g., your-cache.redis.cache.windows.net
REDIS_PORT = int(os.getenv("REDIS_PORT", 6380)) # 6380 for SSL, 6379 for non-SSL
REDIS_PASSWORD = os.getenv("REDIS_PASSWORD", "")
REDIS_USE_SSL = os.getenv("REDIS_USE_SSL", "True").lower() == "true" # Azure Cache for Redis typically uses SSL

if REDIS_USE_SSL:
    CELERY_BROKER_URL = f"rediss://:{REDIS_PASSWORD}@{REDIS_HOST}:{REDIS_PORT}/0"
else:
    CELERY_BROKER_URL = f"redis://:{REDIS_PASSWORD}@{REDIS_HOST}:{REDIS_PORT}/0"

# Construct Celery Result Backend URL (using Redis as well, database 1)
if REDIS_USE_SSL:
    CELERY_RESULT_BACKEND_URL = f"rediss://:{REDIS_PASSWORD}@{REDIS_HOST}:{REDIS_PORT}/1"
else:
    CELERY_RESULT_BACKEND_URL = f"redis://:{REDIS_PASSWORD}@{REDIS_HOST}:{REDIS_PORT}/1"

CELERY_TASK_SERIALIZER = 'json'
CELERY_RESULT_SERIALIZER = 'json'
CELERY_ACCEPT_CONTENT = ['json']
CELERY_TIMEZONE = 'UTC'
CELERY_ENABLE_UTC = True
CELERY_TASK_TRACK_STARTED = True 


# Firebase Cloud Messaging (FCM)
FIREBASE_PROJECT_ID = os.getenv("FIREBASE_PROJECT_ID")
# Path to service account key JSON file. For App Service, consider mounting the file
# or using alternative auth methods if GOOGLE_APPLICATION_CREDENTIALS as a path is difficult.
# If storing JSON content in env var: GOOGLE_APPLICATION_CREDENTIALS_JSON
GOOGLE_APPLICATION_CREDENTIALS = os.getenv("GOOGLE_APPLICATION_CREDENTIALS")

# Feature Flags (Example for password reset)
FEATURE_ENABLE_PASSWORD_RESET = os.getenv("FEATURE_ENABLE_PASSWORD_RESET", "false").lower() == "true"

TEMP_UPLOAD_DIR="/app/temp_uploads"
# celery_app.py
from celery import Celery
from flask import Flask # Will be provided by the main app context later

# Import config to use Redis URLs
import config


import logging
logger = logging.getLogger(__name__)
logger.info(f"Celery App importing config. CELERY_BROKER_URL: {config.CELERY_BROKER_URL}") # Add this log
print(f"DEBUG PRINT: Celery App importing config. CELERY_BROKER_URL: {config.CELERY_BROKER_URL}", flush=True) # Add flush=True

celery = Celery(
    __name__, # Or your main app module name e.g., 'app.celery'
    broker=config.CELERY_BROKER_URL,
    backend=config.CELERY_RESULT_BACKEND_URL,
    include=['sessions.tasks']  
)

# Optional Celery configuration (some might already be in config.py)
celery.conf.update(
    task_serializer=config.CELERY_TASK_SERIALIZER,
    result_serializer=config.CELERY_RESULT_SERIALIZER,
    accept_content=config.CELERY_ACCEPT_CONTENT,
    timezone=config.CELERY_TIMEZONE,
    enable_utc=config.CELERY_ENABLE_UTC,
    broker_connection_retry=True, # Default is True
    broker_connection_max_retries=10, # Default is 100, maybe reduce for faster feedback if it's a persistent issue
    broker_connection_retry_on_startup=True, # Good for robust startup
    task_track_started=config.CELERY_TASK_TRACK_STARTED,
)

# Function to initialize Celery with Flask app context if tasks need it
# This is useful if your tasks need access to app.config or Flask extensions
def init_celery(app: Flask):
    celery.conf.update(app.config)

    class ContextTask(celery.Task):
        def __call__(self, *args, **kwargs):
            with app.app_context():
                return self.run(*args, **kwargs)

    celery.Task = ContextTask
    return celery

# Example: If you want to load tasks from other modules automatically
# celery.autodiscover_tasks(['sessions'], related_name='tasks')
# Ensure 'sessions.tasks' is in the include list above for this to work.
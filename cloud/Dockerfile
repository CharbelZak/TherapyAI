# Use an official Python runtime as a parent image
FROM python:3.9-slim

# Set environment variables for Python
ENV PYTHONDONTWRITEBYTECODE 1
ENV PYTHONUNBUFFERED 1

# Set the working directory in the container
WORKDIR /app

# Install system dependencies (if any)
# For pydub, you might need ffmpeg.
# For Speech SDK, you might need libssl-dev, libasound2 for ALSA (though for server-side file processing, ALSA might not be strictly needed)
# For matplotlib, you might need font packages or other dependencies if generating complex charts with specific fonts.
# For now, let's add ffmpeg as it's a common one for pydub.
RUN apt-get update && apt-get install -y --no-install-recommends \
    ffmpeg \
    # libasound2-plugins \ # Example if Speech SDK needed ALSA runtime, usually not for file processing
    && apt-get clean \
    && rm -rf /var/lib/apt/lists/*

# Copy the requirements file into the container at /app
COPY requirements.txt .

# Install any needed packages specified in requirements.txt
# Using --no-cache-dir to reduce image size
RUN pip install --no-cache-dir -r requirements.txt

# Copy the rest of the application code into the container at /app
COPY . .

# Expose the port Gunicorn will run on (this is for documentation, actual port mapping is done in docker run or docker-compose)
# This should match the port Gunicorn binds to. If Gunicorn binds to 0.0.0.0:$PORT, 
# and $PORT is, for example, 8000 by default in your Procfile or gunicorn command.
EXPOSE 8000 

# The Procfile will handle running Gunicorn and Celery.
# However, Azure App Service uses the Procfile directly.
# For local Docker runs, you might want a default command or use docker-compose.
# If you have a Procfile and want to simulate how App Service might use it,
# you could use a tool like 'honcho' or 'foreman' or just define a startup script.
# For now, let's assume you'll run Gunicorn directly for the web service if not using docker-compose with Procfile.
# CMD ["gunicorn", "--bind", "0.0.0.0:8000", "app:app"]
# Since you have a Procfile, we will use that with docker-compose or a custom entrypoint later.
# For Azure App Service, the Procfile is the primary way to define processes.
# For now, this Dockerfile is focused on building the image with code and dependencies.
# The CMD can be overridden when you run the container.
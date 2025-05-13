from flask import Flask, request, jsonify
from azure.ai.textanalytics import TextAnalyticsClient
from azure.core.credentials import AzureKeyCredential
from azure.cosmos import CosmosClient
from azure.cognitiveservices.speech import PropertyId, ServicePropertyChannel
from azure.cognitiveservices.speech import (
    SpeechConfig, AudioConfig, ResultReason
)
import azure.cognitiveservices.speech as speechsdk
from azure.cognitiveservices.speech.transcription import ConversationTranscriber
from tempfile import NamedTemporaryFile
from pydub import AudioSegment
from io import BytesIO
import matplotlib.pyplot as plt
import numpy as np
import nltk
import base64
import uuid
import os
import time
from dotenv import load_dotenv

# Load environment variables
load_dotenv()


# NLTK for sentence tokenizing
try:
    nltk.data.find('tokenizers/punkt')
except LookupError:
    nltk.download('punkt')
from nltk.tokenize import sent_tokenize


# Set ffmpeg path
AudioSegment.converter = r"C:\Users\sharb\Downloads\ffmpeg-7.1.1-essentials_build\ffmpeg-7.1.1-essentials_build\bin\ffmpeg.exe"

app = Flask(__name__)

# Azure Configuration
SPEECH_KEY = os.getenv("SPEECH_KEY")
SPEECH_REGION = os.getenv("SPEECH_REGION")
TEXT_KEY = os.getenv("TEXT_KEY")
TEXT_ENDPOINT = os.getenv("TEXT_ENDPOINT")
COSMOS_URI = os.getenv("COSMOS_URI")
COSMOS_KEY = os.getenv("COSMOS_KEY")

# Azure Clients
speech_config = SpeechConfig(subscription=SPEECH_KEY, region=SPEECH_REGION)
speech_config.speech_recognition_language = "he-IL"

# Request speaker diarization
speech_config.set_service_property(
    name="speechServiceConnection.diarizationEnabled",
    value="True",
    channel=speechsdk.ServicePropertyChannel.UriQueryParameter
)


text_client = TextAnalyticsClient(endpoint=TEXT_ENDPOINT, credential=AzureKeyCredential(TEXT_KEY))
cosmos_client = CosmosClient(COSMOS_URI, credential=COSMOS_KEY)
cosmos_db = cosmos_client.get_database_client("therapydb")
cosmos_container = cosmos_db.get_container_client("sessions")


@app.route("/analyze-audio", methods=["POST"])
def analyze_audio():
    if 'audio' not in request.files:
        return jsonify({"error": "No file part"}), 400

    file = request.files['audio']

    if file.filename == '':
        return jsonify({"error": "No selected file"}), 400

    os.makedirs("uploads", exist_ok=True)
    file_path = os.path.join("uploads", file.filename)
    file.save(file_path)

    return jsonify({
        "message": "Audio uploaded successfully",
        "file_path": file_path
    })


def create_sentiment_chart(sentences, scores):
    x = np.arange(len(sentences))
    pos = [s.positive for s in scores]
    neu = [s.neutral for s in scores]
    neg = [s.negative for s in scores]
    width = 0.3

    fig, ax = plt.subplots(figsize=(10, 5))
    ax.bar(x - width, pos, width, label='Positive', color='green')
    ax.bar(x, neu, width, label='Neutral', color='blue')
    ax.bar(x + width, neg, width, label='Negative', color='red')
    ax.set_xlabel('Sentence Index')
    ax.set_ylabel('Score')
    ax.set_title("Patient's Emotional Condition")
    ax.legend()

    buffer = BytesIO()
    fig.savefig(buffer, format='png')
    buffer.seek(0)
    return base64.b64encode(buffer.read()).decode()


def analyze_sentiment(sentences):
    results = []
    batch_size = 10  # Max allowed by Azure

    for i in range(0, len(sentences), batch_size):
        batch = sentences[i:i + batch_size]
        response = text_client.analyze_sentiment(
            documents=[{"id": str(j), "language": "he", "text": s} for j, s in enumerate(batch)]
        )
        results.extend([res.confidence_scores for res in response])

    return results



@app.route('/')
def home():
    return "Therapy AI with Speaker Diarization is Live!"


@app.route('/upload-audio-session', methods=['POST'])
def upload_audio_session():
    audio_file = request.files.get("audio")
    therapist_id = request.form.get("therapist_id")
    therapist_email = request.form.get("therapist_email")
    patient_id = request.form.get("patient_id")
    patient_email = request.form.get("patient_email")
    treatment_date = request.form.get("treatment_date")

    if not audio_file:
        return jsonify({"error": "No audio file uploaded"}), 400

    with NamedTemporaryFile(suffix=".wav", delete=False) as tmp:
        # Save uploaded file first
        raw_path = tmp.name.replace(".wav", ".mp4")  # change to .m4a if needed
        with open(raw_path, "wb") as f:
            f.write(audio_file.read())

        # Now load from file properly
        audio = AudioSegment.from_file(raw_path, format="mp4")  # or m4a if needed
        print(f"[DEBUG] Audio duration: {audio.duration_seconds}s, Channels: {audio.channels}")

        audio = audio.set_channels(2).set_frame_rate(16000).set_sample_width(2)
        audio.export(tmp.name, format="wav")
        wav_path = tmp.name

    audio_config = AudioConfig(filename=wav_path)
    # Enable speaker diarization
    speech_config.set_service_property(
        name="speechServiceConnection.diarizationEnabled",
        value="True",
        channel=speechsdk.ServicePropertyChannel.UriQueryParameter
    )

    speech_config.set_service_property(
        name="speechServiceConnection.audioChannelCount",
        value="2",
        channel=speechsdk.ServicePropertyChannel.UriQueryParameter
    )

    speech_config.set_service_property(
        name="speechServiceConnection.enableSeparateRecognitionPerChannel",
        value="True",
        channel=speechsdk.ServicePropertyChannel.UriQueryParameter
    )

    # Use SpeechRecognizer instead
    transcriber = speechsdk.transcription.ConversationTranscriber(speech_config=speech_config, audio_config=audio_config)
    transcriber.properties.set_property(speechsdk.PropertyId.SpeechServiceConnection_RecoLanguage, "he-IL")

    transcripts = []
    speaker_map = {}
    done = False

    def transcribed_handler(evt):
        sid = getattr(evt.result, "speaker_id", None)
        text = evt.result.text
        print(f"[DEBUG] SID: {sid}, Text: {text}")
        transcripts.append({
            "speaker_id": sid,
            "text": text
        })

    def stop_cb(evt):
        nonlocal done
        done = True

    transcriber.transcribed.connect(transcribed_handler)
    transcriber.session_stopped.connect(stop_cb)
    transcriber.canceled.connect(stop_cb)

    transcriber.start_transcribing_async().get()
    while not done:
        time.sleep(0.5)
    transcriber.stop_transcribing_async().get()

    del audio_config
    del transcriber
    os.remove(wav_path)

    print("\n=== Transcripts Collected ===")
    for t in transcripts:
        print(f"{t['speaker_id']}: {t['text']}")
    print("\n=== RAW TRANSCRIPTS ===")
    print(transcripts)

    speaker_map = {}
    speaker_order = []

    for t in transcripts:
        sid = t["speaker_id"]
        if sid and sid not in speaker_map:
            speaker_order.append(sid)
            speaker_map[sid] = None

    if len(speaker_order) >= 2:
        speaker_map[speaker_order[0]] = "Therapist"
        speaker_map[speaker_order[1]] = "Patient"
    elif len(speaker_order) == 1:
        speaker_map[speaker_order[0]] = "Patient"
    else:
        print("No speaker IDs detected — fallback to single speaker as Patient.")
        patient_text = " ".join([t["text"] for t in transcripts])
        therapist_text = ""
        speaker_map = {}
        return jsonify({"error": "No speakers detected in audio"}), 400

    therapist_lines = []
    patient_lines = []

    for t in transcripts:
        role = speaker_map.get(t["speaker_id"])
        if role == "Therapist":
            therapist_lines.append(t["text"])
        elif role == "Patient":
            patient_lines.append(t["text"])

    therapist_text = " ".join(therapist_lines)
    patient_text = " ".join(patient_lines)

    patient_sentences = [s.strip() for s in patient_text.split(".") if s.strip()]

    sentiment_scores = analyze_sentiment(patient_sentences)
    sentiment_chart = create_sentiment_chart(patient_sentences, sentiment_scores)

    session_data = {
        "id": str(uuid.uuid4()),
        "therapist_id": therapist_id,
        "therapist_email": therapist_email,
        "patient_id": patient_id,
        "patient_email": patient_email,
        "treatment_date": treatment_date,
        "therapist_speech": therapist_text,
        "patient_speech": patient_text,
        "sentiment_scores": [
            {
                "sentence": s,
                "positive": round(score.positive, 2),
                "neutral": round(score.neutral, 2),
                "negative": round(score.negative, 2)
            } for s, score in zip(patient_sentences, sentiment_scores)
        ],
        "sentiment_chart": sentiment_chart
    }

    cosmos_container.create_item(body=session_data)
    return jsonify({
        "message": "Audio session processed & saved successfully.",
        "patient_speech": patient_text,
        "sentiment_chart": sentiment_chart  # this is already base64 encoded PNG
    })


if __name__ == '__main__':
    app.run(debug=True)
import os
from azure.ai.textanalytics import TextAnalyticsClient
from azure.core.credentials import AzureKeyCredential
from azure.cosmos import CosmosClient
from azure.cognitiveservices.speech import SpeechConfig
import azure.cognitiveservices.speech as speechsdk
from dotenv import load_dotenv

# Load env vars
load_dotenv()

# Azure Configuration
SPEECH_KEY = os.getenv("SPEECH_KEY")
SPEECH_REGION = os.getenv("SPEECH_REGION")
TEXT_KEY = os.getenv("TEXT_KEY")
TEXT_ENDPOINT = os.getenv("TEXT_ENDPOINT")
COSMOS_URI = os.getenv("COSMOS_URI")
COSMOS_KEY = os.getenv("COSMOS_KEY")

# Load the JWT secret key (specific for JWT signing and verification)
JWT_SECRET_KEY = os.getenv("JWT_SECRET_KEY")

# Specify where to look for the token (Authorization header by default)
JWT_TOKEN_LOCATION = os.getenv("JWT_TOKEN_LOCATION", "headers")

# Cosmos DB Setup
cosmos_client = CosmosClient(COSMOS_URI, credential=COSMOS_KEY)
cosmos_db = cosmos_client.get_database_client("therapydb")
sessions_container = cosmos_db.get_container_client("sessions")

# Text Analytics
text_client = TextAnalyticsClient(endpoint=TEXT_ENDPOINT, credential=AzureKeyCredential(TEXT_KEY))

# Speech Config
speech_config = SpeechConfig(subscription=SPEECH_KEY, region=SPEECH_REGION)
speech_config.speech_recognition_language = "he-IL"
speech_config.set_service_property(
    name="speechServiceConnection.diarizationEnabled",
    value="True",
    channel=speechsdk.ServicePropertyChannel.UriQueryParameter
)

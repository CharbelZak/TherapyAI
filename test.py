@sessions_bp.route('/sessions/upload', methods=['POST'])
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
    session_id = str(uuid.uuid4())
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

    #sessions_container.create_item(body=session_data)
    # Save to processed_data_container
    processed_data_container.create_item(session_data)

    # Notify therapist via FCM
    device_query = "SELECT c.token FROM c WHERE c.user_id=@uid"
    device_params = [{"name": "@uid", "value": therapist_id}]
    device_tokens = list(devices_container.query_items(query=device_query, parameters=device_params, enable_cross_partition_query=True))

    payload = {
        "notification_type": "SESSION_READY",
        "title": "Session Ready for Review",
        "body": f"The transcript for your session with patient is ready.",
        "dataId": session_id
    }

    for device in device_tokens:
        token = device.get("token")
        if token:
            send_fcm_notification(token, payload)
    return jsonify({"message": "Session uploaded successfully"}), 200
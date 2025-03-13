package com.example.therapyai.data.remote;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import com.example.therapyai.R;
import com.example.therapyai.data.local.SessionManager;
import com.example.therapyai.data.repository.ProcessedDataRepository;
import com.example.therapyai.ui.MainActivity;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

public class ProcessingNotificationService extends FirebaseMessagingService {
    private static final String TAG = "ProcessingNotificationService";
    private static final String CHANNEL_ID = "processing_notifications";
    private static final int NOTIFICATION_ID = 1001;

    @Override
    public void onNewToken(@NonNull String token) {
        Log.d(TAG, "Refreshed FCM token: " + token);
        // Register the new token with the server
        DeviceRegistrationManager.getInstance().registerDevice();
    }

    @Override
    public void onMessageReceived(@NonNull RemoteMessage remoteMessage) {
        Log.d(TAG, "Received remote message: " + remoteMessage.getData());

        // Extract data from message
        String title = remoteMessage.getData().get("title");
        String body = remoteMessage.getData().get("body");
        String dataId = remoteMessage.getData().get("data_id");

        if (dataId == null) {
            Log.e(TAG, "Received notification without data_id, ignoring");
            return;
        }

        // If app is in foreground and user is logged in, broadcast the message
        if (SessionManager.getInstance().getUserType() != null) {
            broadcastDataProcessed(dataId);
        }

        // Regardless of app state, show a notification
        showNotification(title, body, dataId);
    }

    private void broadcastDataProcessed(String dataId) {
        Intent intent = new Intent("DATA_PROCESSED");
        intent.putExtra("data_id", dataId);
        LocalBroadcastManager.getInstance(this).sendBroadcast(intent);

        // Also refresh the pending data count
        ProcessedDataRepository.getInstance().refreshPendingData();
    }

    private void showNotification(String title, String body, String dataId) {
        // Create notification channel for Android O and above
        createNotificationChannel();

        // Create intent for when user taps notification
        // TODO: - change this to the relevant data activity.
        // TODO: - Dont notify if in the middle of another session.
        Intent intent = new Intent(this, MainActivity.class);
        intent.putExtra("data_id", dataId);
        intent.putExtra("notification_source", "PROCESSED_DATA");
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);

        PendingIntent pendingIntent = PendingIntent.getActivity(
                this, 0, intent, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT
        );

        // Build notification
        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.baseline_circle_notifications_24)
                .setContentTitle(title != null ? title : "New Data Available")
                .setContentText(body != null ? body : "Your data has been processed and is ready to view")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true);

        // Show notification
        NotificationManager notificationManager =
                (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        notificationManager.notify(NOTIFICATION_ID, builder.build());
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            CharSequence name = "Processing Notifications";
            String description = "Notifications about processed data";
            int importance = NotificationManager.IMPORTANCE_HIGH;

            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, name, importance);
            channel.setDescription(description);

            NotificationManager notificationManager = getSystemService(NotificationManager.class);
            notificationManager.createNotificationChannel(channel);
        }
    }
}
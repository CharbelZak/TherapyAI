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

import com.example.therapyai.R;
import com.example.therapyai.data.local.SessionManager;
import com.example.therapyai.data.repository.NotificationRepository;
import com.example.therapyai.ui.MainActivity;
import com.example.therapyai.ui.browse.InboxActivity;
import com.example.therapyai.ui.browse.ProcessedDataDetailActivity;
import com.example.therapyai.utils.NotificationHelper;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

public class NotificationService extends FirebaseMessagingService {
    private static final String TAG = "NotificationService";
    private static final String CHANNEL_ID = "therapy_ai_channel";
    private static final String CHANNEL_NAME = "Therapy AI Notifications";
    private static final String CHANNEL_DESC = "Notifications from Therapy AI";

    @Override
    public void onMessageReceived(@NonNull RemoteMessage remoteMessage) {
        Log.d(TAG, "From: " + remoteMessage.getFrom());

        // Check if user is signed in - only process notifications if logged in
        if (SessionManager.getInstance().isSessionValid()) {
            // Handle notification here
            handleNotification(remoteMessage);
        } else {
            // User not signed in, ignore the notification
            Log.d(TAG, "User not signed in, ignoring notification");
        }
    }

    private void handleNotification(RemoteMessage remoteMessage) {
        String title = null;
        String body = null;
        String dataId = null;
        String notificationType = null;

        // Prioritize data payload
        if (!remoteMessage.getData().isEmpty()) {
            Log.d(TAG, "Message Data Payload: " + remoteMessage.getData());
            title = remoteMessage.getData().get("title");
            body = remoteMessage.getData().get("body");
            dataId = remoteMessage.getData().get("dataId");
            notificationType = remoteMessage.getData().get("notification_type");

        } else if (remoteMessage.getNotification() != null) { // Fallback to notification payload
            Log.d(TAG, "Message Notification Payload: " + remoteMessage.getNotification().getBody());
            title = remoteMessage.getNotification().getTitle();
            body = remoteMessage.getNotification().getBody();
            // Cannot get dataId from notification payload easily
        }

        // Use default title/body if none provided
        if (title == null) title = getString(R.string.app_name); // Use app name or a default
        if (body == null) body = "You have a new notification."; // Default body

        // Show notification, passing the type and dataId for the intent
//        showNotification(title, body, notificationType, dataId);


        Intent intent;
        PendingIntent pendingIntent;
        int requestCode = (dataId != null) ? dataId.hashCode() : 0;

        if ("SESSION_READY".equals(notificationType)) {
            intent = new Intent(this, InboxActivity.class); // Target InboxActivity
            intent.putExtra("notification_source", "SESSION_READY");
            if (dataId != null) {
                intent = new Intent(this, ProcessedDataDetailActivity.class);
                intent.putExtra("notification_source", notificationType);
                intent.putExtra("data_id", dataId);
            }
            else{
                intent = new Intent(this, InboxActivity.class);
                intent.putExtra("notification_source", notificationType);
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            pendingIntent = PendingIntent.getActivity(this, requestCode, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        } else {
            // Default to MainActivity
            intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            pendingIntent = PendingIntent.getActivity(this, requestCode, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        }

        // Call the specific helper method with the created PendingIntent
        NotificationHelper notificationHelper = new NotificationHelper(this);
        notificationHelper.showNotificationWithPendingIntent(title, body, pendingIntent);
    }

    //TODO: remove this method later, functionality moved to NotificationHelper and handleNotification
    private void showNotification(String title, String messageBody, String notificationType, String dataId) {
        Intent intent;
        if ("SESSION_READY".equals(notificationType)) {
            if (dataId != null) {
                intent = new Intent(this, ProcessedDataDetailActivity.class);
                intent.putExtra("notification_source", notificationType);
                intent.putExtra("data_id", dataId);
            }
            else{
                intent = new Intent(this, InboxActivity.class);
                intent.putExtra("notification_source", notificationType);
            }
        } else { // other notifications in the future
            intent = new Intent(this, MainActivity.class);
        }

        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP); // Use SINGLE_TOP

        // Use a unique request code if you might have different intents based on dataId later
        int requestCode = (dataId != null) ? dataId.hashCode() : 0;
        PendingIntent pendingIntent = PendingIntent.getActivity(this, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        createNotificationChannel(); // Ensure channel exists

        NotificationCompat.Builder notificationBuilder =
                new NotificationCompat.Builder(this, CHANNEL_ID)
                        .setSmallIcon(R.drawable.ic_notification)
                        .setContentTitle(title)
                        .setContentText(messageBody)
                        .setAutoCancel(true)
                        .setContentIntent(pendingIntent)
                        .setPriority(NotificationCompat.PRIORITY_HIGH);

        NotificationManager notificationManager =
                (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);


        notificationManager.notify(1 , notificationBuilder.build());
    }


    private void createNotificationChannel() {
        // API 26+ because the NotificationChannel class is new and not in the support library
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription(CHANNEL_DESC);

            NotificationManager notificationManager = getSystemService(NotificationManager.class);
            notificationManager.createNotificationChannel(channel);
        }
    }

    @Override
    public void onNewToken(@NonNull String token) {
        Log.d(TAG, "Refreshed token: " + token);

        if (SessionManager.getInstance().isSessionValid()) {
            NotificationRepository.getInstance().updateDeviceToken(token);
        }
    }


}
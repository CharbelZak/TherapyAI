package com.example.therapyai.ui.browse;

import android.os.Bundle;
import android.text.method.LinkMovementMethod;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import com.example.therapyai.R;

public class AboutActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_about);

        // Enable clickable links in the client section
        TextView clientContent = findViewById(R.id.text_client_content);
        clientContent.setMovementMethod(LinkMovementMethod.getInstance());
    }
}

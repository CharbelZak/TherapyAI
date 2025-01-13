package com.example.therapyai.ui.fragments.therapist;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;

import androidx.appcompat.app.AppCompatActivity;

import com.example.therapyai.R;

public class AddCardActivity extends AppCompatActivity {

    private EditText titleEditText, descEditText;
    private Button saveButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_card);

        titleEditText = findViewById(R.id.titleEditText);
        descEditText = findViewById(R.id.descEditText);
        saveButton = findViewById(R.id.saveButton);

        saveButton.setOnClickListener(v -> {
            String title = titleEditText.getText().toString().trim();
            String desc = descEditText.getText().toString().trim();

            Intent data = new Intent();
            data.putExtra("title", title);
            data.putExtra("description", desc);
            setResult(RESULT_OK, data);
            finish();
        });
    }
}

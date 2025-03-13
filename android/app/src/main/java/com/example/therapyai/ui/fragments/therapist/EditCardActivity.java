package com.example.therapyai.ui.fragments.therapist;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.example.therapyai.R;
import com.example.therapyai.TherapyAIApp;
import com.example.therapyai.data.local.db.AppDatabase;
import com.example.therapyai.data.local.models.CardItem;

public class EditCardActivity extends AppCompatActivity {

    private EditText titleEditText, descEditText;
    private Button updateButton;
    private int position = -1;

    // TODO: add relevant data to edit
    public static final String EXTRA_TITLE = "extra_title";
    public static final String EXTRA_DESCRIPTION = "extra_description";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_edit_card);

        titleEditText = findViewById(R.id.titleEditText);
        descEditText = findViewById(R.id.descEditText);
        updateButton = findViewById(R.id.updateButton);

        // Get the title and description from the intent
        String title = getIntent().getStringExtra(EXTRA_TITLE);
        String description = getIntent().getStringExtra(EXTRA_DESCRIPTION);

        Toolbar toolbar = findViewById(R.id.childToolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(title);
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }


        // Get data from intent
        Intent intent = getIntent();
        if (intent != null) {
            String oldTitle = intent.getStringExtra("title");
            String oldDesc = intent.getStringExtra("description");
            position = intent.getIntExtra("position", -1);

            titleEditText.setText(oldTitle);
            descEditText.setText(oldDesc);
        }

        updateButton.setOnClickListener(v -> {
            String newTitle = titleEditText.getText().toString().trim();
            String newDesc = descEditText.getText().toString().trim();

            // Don't update if title is empty
            if (newTitle.isEmpty()) {
                titleEditText.setError("Title is required");
                return;
            }
            AppDatabase db = TherapyAIApp.getInstance().getDb();
            // Get the original card and update it
            CardItem updatedCard = db.cardDao().getCardByTitle(getIntent().getStringExtra("title"));
            if (updatedCard != null) {
                updatedCard.setTitle(newTitle);
                updatedCard.setDescription(newDesc);
                db.cardDao().updateCard(updatedCard);
            }

            Intent data = new Intent();
            data.putExtra("position", position);
            data.putExtra("title", newTitle);
            data.putExtra("description", newDesc);
            setResult(RESULT_OK, data);
            finish();
        });
    }
}

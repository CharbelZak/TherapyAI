package com.example.therapyai.ui.fragments.therapist;

import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.example.therapyai.R;
import com.example.therapyai.TherapyAIApp;
import com.example.therapyai.data.local.db.AppDatabase;
import com.example.therapyai.data.local.models.CardItem;

public class AddCardActivity extends AppCompatActivity {

    private EditText titleEditText, descEditText;
    private Button saveButton;

    public static final String EXTRA_TITLE = "extra_title";
    public static final String EXTRA_DESCRIPTION = "extra_description";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_card);

        // Get the title and description from the intent
        String title = getIntent().getStringExtra(EXTRA_TITLE);
        String description = getIntent().getStringExtra(EXTRA_DESCRIPTION);

        Toolbar toolbar = findViewById(R.id.childToolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(title);
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        titleEditText = findViewById(R.id.titleEditText);
        descEditText = findViewById(R.id.descEditText);
        saveButton = findViewById(R.id.saveButton);

        saveButton.setOnClickListener(v -> {
            String cardTitle = titleEditText.getText().toString().trim();
            String desc = descEditText.getText().toString().trim();

            // Don't save if title is empty
            if (title.isEmpty()) {
                titleEditText.setError("Title is required");
                return;
            }

            // Create new card and save to database
            CardItem newCard = new CardItem(cardTitle, desc, "All"); // Default to "All" category
            AppDatabase db = TherapyAIApp.getInstance().getDb();
            db.cardDao().insertCard(newCard);

            finish();
        });
    }
}

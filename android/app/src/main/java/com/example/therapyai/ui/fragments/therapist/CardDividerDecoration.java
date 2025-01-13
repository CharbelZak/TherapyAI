package com.example.therapyai.ui.fragments.therapist;


import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

public class CardDividerDecoration extends RecyclerView.ItemDecoration {
    private Paint paint;

    public CardDividerDecoration(Context context) {
        paint = new Paint();
        paint.setColor(ContextCompat.getColor(context, android.R.color.darker_gray)); // You can change this color
        paint.setStrokeWidth(1); // Divider thickness in pixels
    }

    @Override
    public void onDrawOver(@NonNull Canvas canvas, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
        int left = parent.getPaddingLeft();
        int right = parent.getWidth() - parent.getPaddingRight();

        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            RecyclerView.LayoutParams params = (RecyclerView.LayoutParams) child.getLayoutParams();

            // Draw top divider
            float top = child.getTop() + params.topMargin;
            canvas.drawLine(left, top, right, top, paint);

            // Draw bottom divider for the last item
            if (i == parent.getChildCount() - 1) {
                float bottom = child.getBottom() + params.bottomMargin;
                canvas.drawLine(left, bottom, right, bottom, paint);
            }
        }
    }
}

package com.example.therapyai.ui.sessions.defaultAudio;


import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

// A simple wave view that draws amplitude values in a scrolling manner.
public class AudioVisualizerView extends View {

    private static final int MAX_POINTS = 200; // number of points to draw

    private float[] amplitudes;  // circular buffer
    private int index = 0;

    private Paint paint;

    public AudioVisualizerView(Context context) {
        super(context);
        init();
    }

    public AudioVisualizerView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        amplitudes = new float[MAX_POINTS];
        paint = new Paint();
        paint.setColor(Color.RED);
        paint.setStrokeWidth(2f);
        paint.setStyle(Paint.Style.STROKE);
    }

    /**
     * Update wave with a new amplitude value
     * @param amplitude the new amplitude (0 - 32767 range typical)
     */
    public void updateAmplitude(float amplitude) {
        // Convert to a scale for display
        float scaled = Math.min(amplitude / 200.0f, 100f);
        amplitudes[index] = scaled;
        index++;
        if (index >= MAX_POINTS) {
            index = 0;
        }
        invalidate(); // redraw
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        float width = getWidth();
        float height = getHeight();
        float centerY = height / 2;

        // We'll draw the wave as a path across the view
        float spacing = width / (float)MAX_POINTS;

        float x = 0;
        // Start drawing from the 'index' as the latest point
        int currentIndex = index;
        for (int i = 0; i < MAX_POINTS; i++) {
            int drawIndex = (currentIndex + i) % MAX_POINTS;
            float y = amplitudes[drawIndex];
            // We offset y from center
            float posY = centerY - y;
            if (i > 0) {
                // Draw line from previous x,y to current
                float prevX = x - spacing;
                float prevY = centerY - amplitudes[(drawIndex - 1 + MAX_POINTS) % MAX_POINTS];
                canvas.drawLine(prevX, prevY, x, posY, paint);
            }
            x += spacing;
        }
    }
}

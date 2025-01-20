package com.example.therapyai.ui.sessions.defaultAudio;

import androidx.annotation.Nullable;
import com.cleveroad.audiovisualization.DbmHandler;

public class MediaRecorderDbmHandler extends DbmHandler<float[]> {

    @Override
    protected void onDataReceivedImpl(@Nullable float[] data,
                                      int layersCount,
                                      float[] dBmArray,
                                      float[] ampsArray) {
        // 1) data is your float[] you passed in onDataReceived()
        // 2) dBmArray and ampsArray are the internal buffers that get sent to audioVisualization.onDataReceived(...)

        if (data == null || data.length == 0) {
            return; // No amplitude data
        }

        // Suppose data[0] is the amplitude in dB
        float amplitudeDb = data[0];

        // Fill the internal arrays the visualizer uses. Typically, you can set index 0 or all indices:
        // We'll just place amplitudeDb in the 0th position of each array for a basic waveform.
        dBmArray[0] = amplitudeDb;
        ampsArray[0] = amplitudeDb;
    }

    /**
     * Feed the current max amplitude to the visualizer.
     */
    public void setCurrentAmplitude(int amplitude) {
        // Avoid log(0)
        if (amplitude < 1) amplitude = 1;

        // Convert raw amplitude to decibels: 20 * log10(amplitude)
        float amplitudeDb = (float) (20 * Math.log10(amplitude));

        // Now call the single-argument onDataReceived(TData data).
        // Our TData is float[], so this compiles properly.
        onDataReceived(new float[]{ amplitudeDb });
    }
}

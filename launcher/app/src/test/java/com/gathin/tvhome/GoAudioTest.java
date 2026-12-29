package com.gathin.tvhome;

import android.bluetooth.BluetoothClass;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class GoAudioTest {
    @Test public void knownHeadsetsGetTheCaseHintEvenWhenTheNameIsMissing() {
        assertEquals(R.string.go_audio_headphones_failed,
                GoAudio.connectionFailure(BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES, null));
        assertEquals(R.string.go_audio_headphones_failed,
                GoAudio.connectionFailure(BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET, "Mis audífonos"));
    }

    @Test public void freeClipDoesNotRequireAnAccurateBluetoothClass() {
        assertEquals(R.string.go_audio_headphones_failed,
                GoAudio.connectionFailure(BluetoothClass.Device.AUDIO_VIDEO_UNCATEGORIZED, "HUAWEI FreeClip 2"));
        assertEquals(R.string.go_audio_headphones_failed, GoAudio.connectionFailure(-1, "freeclip 2"));
    }

    @Test public void speakersAndUnknownDevicesGetGeneralAdvice() {
        assertEquals(R.string.go_audio_failed,
                GoAudio.connectionFailure(BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER, "Bose SoundLink Micro"));
        assertEquals(R.string.go_audio_failed, GoAudio.connectionFailure(-1, null));
        assertEquals(R.string.go_audio_failed, GoAudio.connectionFailure(-1, "Mi parlante"));
    }
}

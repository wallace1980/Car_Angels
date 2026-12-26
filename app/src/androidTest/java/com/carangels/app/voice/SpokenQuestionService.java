package com.carangels.app.voice;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.RemoteException;
import android.speech.RecognitionService;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * "Hears" one question, word by word. In Italian it hears nothing, and in German it crashes, to try that too.
 *
 * In Java, because it runs in the process of the test app, which has no Kotlin library of its own.
 */
public class SpokenQuestionService extends RecognitionService {
    static final String QUESTION = "what is the tightening torque of the wheel nuts";
    private static final long WORD = 250;

    private final Handler main = new Handler(Looper.getMainLooper());

    @Override
    protected void onStartListening(Intent intent, Callback listener) {
        String language = String.valueOf(intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE));
        if (language.startsWith("de")) Process.killProcess(Process.myPid());
        send(0, () -> { listener.readyForSpeech(new Bundle()); listener.beginningOfSpeech(); });
        if (language.startsWith("it")) {
            send(1, () -> listener.error(SpeechRecognizer.ERROR_SPEECH_TIMEOUT));
            return;
        }
        List<String> words = Arrays.asList(QUESTION.split(" "));
        for (int i = 1; i <= words.size(); i++) {
            int heard = i;
            send(i, () -> {
                listener.rmsChanged(heard % 2 == 0 ? 9f : 3f);
                listener.partialResults(result(String.join(" ", words.subList(0, heard))));
            });
        }
        send(words.size() + 2, () -> listener.results(result(QUESTION)));
    }

    @Override
    protected void onStopListening(Callback listener) {
        main.removeCallbacksAndMessages(null);
        send(0, () -> listener.results(result(QUESTION)));
    }

    @Override
    protected void onCancel(Callback listener) {
        main.removeCallbacksAndMessages(null);
    }

    private interface Message { void send() throws RemoteException; }

    private void send(int words, Message message) {
        main.postDelayed(() -> {
            try { message.send(); } catch (RemoteException e) { throw new RuntimeException(e); }
        }, WORD * words);
    }

    private static Bundle result(String text) {
        Bundle bundle = new Bundle();
        bundle.putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, new ArrayList<>(List.of(text)));
        return bundle;
    }
}

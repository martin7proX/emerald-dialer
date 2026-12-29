package ru.henridellal.dialer;

import android.app.Activity;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.ContactsContract;
import android.telecom.Call;
import android.telecom.CallAudioState;
import android.telecom.VideoProfile;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

public class EmeraldCallActivity extends Activity {
    public static EmeraldCallActivity instance;

    private TextView callerText;
    private TextView statusText;
    private EditText dtmfInput;
    private Button answerBtn;
    private Button hangupBtn;
    private Button speakerBtn;
    private Button muteBtn;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Call trackedCall;

    private final Call.Callback callCallback = new Call.Callback() {
        @Override
        public void onStateChanged(Call call, int state) {
            updateUi();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        instance = this;

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            getWindow().addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED |
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            );
        }

        buildLayout();
        updateUi();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (trackedCall != null) {
            trackedCall.unregisterCallback(callCallback);
            trackedCall = null;
        }
        if (instance == this) {
            instance = null;
        }
    }

    private void buildLayout() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setBackgroundColor(Color.parseColor("#121212"));
        root.setPadding(16, 12, 16, 12);

        // Levá část: Informace o volajícím + hlavní tlačítka
        LinearLayout leftPane = new LinearLayout(this);
        leftPane.setOrientation(LinearLayout.VERTICAL);
        leftPane.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams leftParams = new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.MATCH_PARENT, 1.4f
        );
        leftParams.setMargins(0, 0, 16, 0);
        leftPane.setLayoutParams(leftParams);

        callerText = new TextView(this);
        callerText.setTextColor(Color.WHITE);
        callerText.setTextSize(22f);
        callerText.setSingleLine(true);
        leftPane.addView(callerText);

        statusText = new TextView(this);
        statusText.setTextColor(Color.parseColor("#BBBBBB"));
        statusText.setTextSize(15f);
        statusText.setPadding(0, 2, 0, 8);
        leftPane.addView(statusText);

        // Řádek pro zadané DTMF znaky + zobrazení SW klávesnice
        LinearLayout dtmfBar = new LinearLayout(this);
        dtmfBar.setOrientation(LinearLayout.HORIZONTAL);
        dtmfBar.setPadding(0, 0, 0, 8);

        dtmfInput = new EditText(this);
        dtmfInput.setHint("DTMF (klávesnice / číselník)");
        dtmfInput.setTextColor(Color.WHITE);
        dtmfInput.setHintTextColor(Color.GRAY);
        dtmfInput.setTextSize(14f);
        dtmfInput.setSingleLine(true);
        dtmfInput.setInputType(InputType.TYPE_CLASS_PHONE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            dtmfInput.setShowSoftInputOnFocus(true);
        }
        dtmfInput.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        ));
        dtmfBar.addView(dtmfInput);

        Button kbBtn = new Button(this);
        kbBtn.setText("KB");
        kbBtn.setTextSize(13f);
        kbBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dtmfInput.requestFocus();
                handler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                        if (imm != null) {
                            imm.toggleSoftInput(InputMethodManager.SHOW_FORCED, 0);
                        }
                    }
                }, 100);
            }
        });
        dtmfBar.addView(kbBtn);
        leftPane.addView(dtmfBar);

        // Řádek hlavních tlačítek vedle sebe
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        answerBtn = makeActionButton("PŘIJMOUT", Color.parseColor("#2E7D32"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (EmeraldInCallService.currentCall != null) {
                    EmeraldInCallService.currentCall.answer(VideoProfile.STATE_AUDIO_ONLY);
                }
            }
        });
        btnRow.addView(answerBtn);

        speakerBtn = makeActionButton("REPRO", Color.parseColor("#37474F"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                EmeraldInCallService svc = EmeraldInCallService.instance;
                if (svc != null && svc.getCallAudioState() != null) {
                    boolean isSpeaker = svc.getCallAudioState().getRoute() == CallAudioState.ROUTE_SPEAKER;
                    svc.setAudioRoute(isSpeaker ? CallAudioState.ROUTE_WIRED_OR_EARPIECE : CallAudioState.ROUTE_SPEAKER);
                    updateUi();
                }
            }
        });
        btnRow.addView(speakerBtn);

        muteBtn = makeActionButton("ZTLUMIT", Color.parseColor("#37474F"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                EmeraldInCallService svc = EmeraldInCallService.instance;
                if (svc != null && svc.getCallAudioState() != null) {
                    svc.setMuted(!svc.getCallAudioState().isMuted());
                    updateUi();
                }
            }
        });
        btnRow.addView(muteBtn);

        hangupBtn = makeActionButton("ZAVĚSIT", Color.parseColor("#C62828"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Call c = EmeraldInCallService.currentCall;
                if (c != null) {
                    if (c.getState() == Call.STATE_RINGING) {
                        c.reject(false, null);
                    } else {
                        c.disconnect();
                    }
                }
            }
        });
        btnRow.addView(hangupBtn);

        leftPane.addView(btnRow);
        root.addView(leftPane);

        // Pravá část: Malý kompaktní DTMF číselník, který nepřekáží
        GridLayout pad = new GridLayout(this);
        pad.setColumnCount(3);
        pad.setRowCount(4);
        LinearLayout.LayoutParams padParams = new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.MATCH_PARENT, 1.0f
        );
        pad.setLayoutParams(padParams);

        String[] keys = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#"};
        for (final String k : keys) {
            Button b = new Button(this);
            b.setText(k);
            b.setTextSize(16f);
            b.setTextColor(Color.WHITE);
            b.setBackgroundColor(Color.parseColor("#263238"));
            b.setPadding(0, 0, 0, 0);

            GridLayout.LayoutParams gp = new GridLayout.LayoutParams();
            gp.width = 0;
            gp.height = 0;
            gp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            gp.rowSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            gp.setMargins(3, 3, 3, 3);
            b.setLayoutParams(gp);

            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    sendDtmf(k.charAt(0));
                }
            });
            pad.addView(b);
        }

        root.addView(pad);
        setContentView(root);
    }

    private Button makeActionButton(String text, int bgColor, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(Color.WHITE);
        b.setTextSize(13f);
        b.setBackgroundColor(bgColor);
        b.setPadding(8, 12, 8, 12);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        );
        lp.setMargins(4, 0, 4, 0);
        b.setLayoutParams(lp);
        b.setOnClickListener(listener);
        return b;
    }

    private void sendDtmf(final char c) {
        final Call call = EmeraldInCallService.currentCall;
        if (call != null && call.getState() == Call.STATE_ACTIVE) {
            call.playDtmfTone(c);
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    call.stopDtmfTone();
                }
            }, 150);
            dtmfInput.append(String.valueOf(c));
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            int code = event.getKeyCode();
            Call call = EmeraldInCallService.currentCall;

            if (code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER) {
                if (call != null && call.getState() == Call.STATE_RINGING) {
                    call.answer(VideoProfile.STATE_AUDIO_ONLY);
                    return true;
                }
            }

            char ch = event.getMatch(new char[]{'0','1','2','3','4','5','6','7','8','9','*','#'});
            if (ch != 0) {
                sendDtmf(ch);
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    public void updateUi() {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                Call call = EmeraldInCallService.currentCall;
                if (call != trackedCall) {
                    if (trackedCall != null) {
                        trackedCall.unregisterCallback(callCallback);
                    }
                    trackedCall = call;
                    if (trackedCall != null) {
                        trackedCall.registerCallback(callCallback);
                    }
                }

                if (call == null) {
                    statusText.setText("Hovor ukončen");
                    handler.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            android.content.Intent intent = new android.content.Intent(EmeraldCallActivity.this, DialerActivity.class);
                            intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP);
                            startActivity(intent);
                            finish();
                        }
                    }, 500);
                    return;
                }

                String number = "";
                if (call.getDetails() != null && call.getDetails().getHandle() != null) {
                    number = call.getDetails().getHandle().getSchemeSpecificPart();
                }
                String name = resolveContactName(number);
                callerText.setText(name != null ? name + " (" + number + ")" : number);

                int state = call.getState();
                answerBtn.setVisibility(state == Call.STATE_RINGING ? View.VISIBLE : View.GONE);

                switch (state) {
                    case Call.STATE_RINGING:
                        statusText.setText("Příchozí hovor...");
                        break;
                    case Call.STATE_DIALING:
                    case Call.STATE_CONNECTING:
                        statusText.setText("Vytáčení...");
                        break;
                    case Call.STATE_ACTIVE:
                        statusText.setText("Hovor probíhá");
                        break;
                    case Call.STATE_HOLDING:
                        statusText.setText("Přidrženo");
                        break;
                    case Call.STATE_DISCONNECTED:
                        statusText.setText("Ukončeno");
                        break;
                    default:
                        statusText.setText("");
                        break;
                }

                EmeraldInCallService svc = EmeraldInCallService.instance;
                if (svc != null && svc.getCallAudioState() != null) {
                    boolean isSpeaker = svc.getCallAudioState().getRoute() == CallAudioState.ROUTE_SPEAKER;
                    speakerBtn.setBackgroundColor(Color.parseColor(isSpeaker ? "#1565C0" : "#37474F"));
                    boolean isMuted = svc.getCallAudioState().isMuted();
                    muteBtn.setBackgroundColor(Color.parseColor(isMuted ? "#E65100" : "#37474F"));
                }
            }
        });
    }

    private String resolveContactName(String number) {
        if (number == null || number.isEmpty()) return null;
        try {
            Uri uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number));
            Cursor cursor = getContentResolver().query(uri, new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME}, null, null, null);
            if (cursor != null) {
                try {
                    if (cursor.moveToFirst()) {
                        return cursor.getString(0);
                    }
                } finally {
                    cursor.close();
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }
}

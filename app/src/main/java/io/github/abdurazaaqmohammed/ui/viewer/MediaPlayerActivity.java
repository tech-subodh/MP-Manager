package io.github.abdurazaaqmohammed.ui.viewer;

import android.app.Activity;
import android.app.PendingIntent;
import android.app.PictureInPictureParams;
import android.app.RemoteAction;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadataRetriever;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.util.Rational;
import android.util.TypedValue;
import android.util.Log;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.view.Gravity;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.honey.product.R;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.data.prefs.ListPrefs;
import io.github.abdurazaaqmohammed.domain.files.FileSorting;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.ui.editor.FilePickerDialog;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;

import java.io.File;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.BitmapUtils;
import io.github.abdurazaaqmohammed.util.io.FileUtils;

public class MediaPlayerActivity extends BaseActivity implements
        PlayerManager.PlaybackCallback,
        PlayerManager.VideoSizeChangedListener,
        PlayerManager.SubtitleListener,
        SurfaceHolder.Callback {

    private static final String PREF_ORIENTATION_MODE = "player_orientation_mode";
    private static final int ORIENTATION_FOLLOW = 0;
    private static final int ORIENTATION_LANDSCAPE = 1;
    private static final int ORIENTATION_PORTRAIT = 2;

    private PlayerManager playerManager;
    private SurfaceView surfaceView;
    private FrameLayout videoContainer;
    private LinearLayout artworkContainer, abRepeatBar, controlsContainer;
    private Toolbar toolbar;
    private ImageView artworkView;
    private TextView trackTitle, trackArtist, trackAlbum, currentTime, totalTime, speedLabel, errorMessage, bufferingIndicator, subtitleView;
    private ImageButton btnPlayPause, btnNext, btnPrevious, btnRewind, btnFastForward, btnRepeat, btnShuffle, btnMute, btnQueue, btnLock, btnSettings, btnAspect, btnOrientation, btnUnlock, btnMinimize, btnPip, btnCast;
    private boolean isMinimizing;
    private boolean pipActive;
    private Button btnSetA, btnSetB;
    private ImageButton btnClearAB;
    private SeekBar seekBar, speedSeekBar, volumeSeekBar;
    private RecyclerView queueList;
    private PlayerQueueAdapter queueAdapter;
    private boolean controlsLocked;
    private boolean controlsVisible = true;
    private boolean userIsSeeking;
    private boolean pausedForBackground;
    private boolean codecBusy;
    private MediaItem codecPromptedItem;
    private ProgressManager codecProgressDialog;
    private volatile java.util.concurrent.Future<?> codecTask;
    private volatile int codecGeneration;
    private MediaItem pendingSoftwareItem;
    private int videoW;
    private int videoH;
    private int aspectMode;
    // Screen orientation mode: 0 = follow system, 1 = landscape, 2 = portrait
    private int orientationMode;
    private boolean forceFullScreen;
    private boolean autoOrient;
    private boolean extendIntoCutout;
    private boolean autoEnterPip;
    private boolean loopCurrentVideo;
    private int fitRetryCount;
    private SharedPreferences prefs;
    private GestureDetector gestureDetector;
    private View seekOverlay;
    private TextView seekDeltaText, seekTargetText, speedOverlay;
    private boolean isSwipeSeeking;
    private float touchStartX, touchStartY;
    private int seekStartPosition, seekTargetPosition;
    private boolean temporarySpeedActive;
    private int temporarySpeedIndex;
    private float temporarySpeedStartY;
    private float temporarySpeedOriginal;
    private final float[] temporarySpeeds = {0.25f, 0.5f, 0.75f, 1f, 1.5f, 2f, 2.5f, 3f};
    private VelocityTracker velocityTracker;
    private final Handler autoHideHandler = new Handler(Looper.getMainLooper());
    private final Runnable autoHideRunnable = this::hideControls;
    private final Runnable autoHideUnlockRunnable = this::hideUnlock;
    private final Handler sleepTimerHandler = new Handler(Looper.getMainLooper());
    private Runnable sleepTimerRunnable;
    private long sleepTimerDeadline;
    private AlertDialog optionsDialog;
    private AlertDialog castDialog;
    private java.util.concurrent.Future<?> castTask;
    private java.util.concurrent.Future<?> siblingScanTask;
    private int castGeneration;
    private int siblingScanGeneration;
    private boolean pipReceiverRegistered;
    private String pendingPlayPath;
    private long lastVisibleVideoProgressUpdate;

    private static final String PIP_ACTION_PLAY = "com.honey.product.action.VIDEO_PIP_PLAY";
    private static final String PIP_ACTION_PREVIOUS = "com.honey.product.action.VIDEO_PIP_PREVIOUS";
    private static final String PIP_ACTION_NEXT = "com.honey.product.action.VIDEO_PIP_NEXT";

    private final BroadcastReceiver pipActionReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            String action = intent.getAction();
            if (PIP_ACTION_PLAY.equals(action)) playerManager.playPause();
            else if (PIP_ACTION_PREVIOUS.equals(action)) playerManager.previous();
            else if (PIP_ACTION_NEXT.equals(action)) playerManager.next();
            updatePipActions();
        }
    };

    private static final class SleepTimerTask implements Runnable {
        private final WeakReference<MediaPlayerActivity> activityReference;

        SleepTimerTask(MediaPlayerActivity activity) {
            activityReference = new WeakReference<>(activity);
        }

        @Override public void run() {
            MediaPlayerActivity activity = activityReference.get();
            if (activity == null || activity.isDestroyed()) return;
            activity.sleepTimerRunnable = null;
            activity.sleepTimerDeadline = 0;
            if (activity.playerManager.getState() == PlayerManager.PlayState.PLAYING) {
                activity.playerManager.pause();
            }
            MpFeedback.show(activity, activity.getString(R.string.sleep_timer_finished), null);
        }
    }

    public static void open(Activity activity) {
        Intent intent = new Intent(activity, MediaPlayerActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        activity.startActivity(intent);
    }

    public static void openAndPlay(Activity activity, String filePath) {
        Intent intent = new Intent(activity, MediaPlayerActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        intent.putExtra("play_path", filePath);
        activity.startActivity(intent);
    }

    /**
     * The player edge-to-edge and hides the system bars itself; the shared
     * theming layer must not repaint them (its surface color is exactly the
     * light strip the user sees above the video).
     */
    @Override
    protected boolean themeAppliesSystemBars() {
        return false;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Edge-to-edge: let the window draw behind the status/navigation bars.
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_media_player);

        playerManager = PlayerManager.getInstance(this);
        prefs = PreferenceManager.getDefaultSharedPreferences(this);
        playerManager.registerCallback(this);
        playerManager.setVideoSizeChangedListener(this);
        playerManager.registerSubtitleListener(this);

        initViews();
        applyCutoutMode();
        applyOrientation();
        applySystemBars();
        setupControls();
        setupSeekBar();
        setupVideoSurface();
        setupQueueList();
        playerManager.setVideoAutoplayNext(prefs.getBoolean("video_autoplay_next", true));
        MediaItem current = playerManager.getCurrentItem();
        if (current != null && current.isVideo) {
            loopCurrentVideo = prefs.getBoolean("video_loop_playback",
                    playerManager.getRepeatMode() == PlayerManager.RepeatMode.ONE);
            playerManager.setRepeatMode(loopCurrentVideo
                    ? PlayerManager.RepeatMode.ONE : PlayerManager.RepeatMode.OFF);
            playerManager.setShuffle(prefs.getBoolean("video_random_playback", playerManager.isShuffle()));
        }

        String playPath = getIntent().getStringExtra("play_path");
        if (playPath != null) {
            if (!isCurrentlyLoadedPath(playPath)) {
                playPathWithSiblings(playPath);
            }
        } else if (playerManager.getState() == PlayerManager.PlayState.IDLE && playerManager.getQueue().isEmpty()) {
            finish();
        }

        updateUIForCurrentItem();
        updateControlsState();
        updatePlayPauseIcon();
    }

    private void initViews() {
        surfaceView = findViewById(R.id.surfaceView);
        videoContainer = findViewById(R.id.videoContainer);
        artworkContainer = findViewById(R.id.artworkContainer);
        abRepeatBar = findViewById(R.id.abRepeatBar);
        controlsContainer = findViewById(R.id.controlsContainer);
        artworkView = findViewById(R.id.artworkView);
        trackTitle = findViewById(R.id.trackTitle);
        trackArtist = findViewById(R.id.trackArtist);
        trackAlbum = findViewById(R.id.trackAlbum);
        currentTime = findViewById(R.id.currentTime);
        totalTime = findViewById(R.id.totalTime);
        speedLabel = findViewById(R.id.speedLabel);
        errorMessage = findViewById(R.id.errorMessage);
        bufferingIndicator = findViewById(R.id.bufferingIndicator);
        subtitleView = findViewById(R.id.subtitleView);
        applySubtitleStyle();
        seekOverlay = findViewById(R.id.seekOverlay);
        seekDeltaText = findViewById(R.id.seekDeltaText);
        seekTargetText = findViewById(R.id.seekTargetText);
        speedOverlay = findViewById(R.id.speedOverlay);
        toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationIcon(R.drawable.ic_arrow_back_24);
        toolbar.setNavigationContentDescription(R.string.back);
        toolbar.setNavigationOnClickListener(v -> finish());

        btnPlayPause = findViewById(R.id.btnPlayPause);
        btnNext = findViewById(R.id.btnNext);
        btnPrevious = findViewById(R.id.btnPrevious);
        btnRewind = findViewById(R.id.btnRewind);
        btnFastForward = findViewById(R.id.btnFastForward);
        btnRepeat = findViewById(R.id.btnRepeat);
        btnShuffle = findViewById(R.id.btnShuffle);
        btnMute = findViewById(R.id.btnMute);
        btnQueue = findViewById(R.id.btnQueue);
        btnLock = findViewById(R.id.btnLock);
        btnMinimize = findViewById(R.id.btnMinimize);
        btnMinimize.setVisibility(View.GONE);
        btnSettings = findViewById(R.id.btnSettings);
        btnAspect = findViewById(R.id.btnAspect);
        btnOrientation = findViewById(R.id.btnOrientation);
        btnUnlock = findViewById(R.id.btnUnlock);
        btnPip = findViewById(R.id.btnPip);
        btnCast = findViewById(R.id.btnCast);
        btnSetA = findViewById(R.id.btnSetA);
        btnSetB = findViewById(R.id.btnSetB);
        btnClearAB = findViewById(R.id.btnClearAB);

        seekBar = findViewById(R.id.seekBar);
        speedSeekBar = findViewById(R.id.speedSeekBar);
        volumeSeekBar = findViewById(R.id.volumeSeekBar);
        queueList = findViewById(R.id.queueList);
        videoW = playerManager.getLastVideoWidth();
        videoH = playerManager.getLastVideoHeight();
        aspectMode = prefs.getInt("video_aspect_mode", 0);
        orientationMode = prefs.getInt(PREF_ORIENTATION_MODE, ORIENTATION_FOLLOW);
        forceFullScreen = prefs.getBoolean("video_force_full_screen", true);
        autoOrient = prefs.getBoolean("video_auto_orientation", false);
        extendIntoCutout = prefs.getBoolean("video_extend_cutout", false);
        autoEnterPip = prefs.getBoolean("video_auto_pip", true);
        videoContainer.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, orr, ob) -> {
            if (r - l != orr - ol || b - t != ob - ot) fitVideo();
        });
        videoContainer.post(this::fitVideo);
    }

    private void setupControls() {
        btnPlayPause.setOnClickListener(v -> playerManager.playPause());
        btnNext.setOnClickListener(v -> { playerManager.next(); showControlsTemporarily(); });
        btnPrevious.setOnClickListener(v -> { playerManager.previous(); showControlsTemporarily(); });
        btnRewind.setOnClickListener(v -> { playerManager.skipBackward(); showControlsTemporarily(); });
        btnFastForward.setOnClickListener(v -> { playerManager.skipForward(); showControlsTemporarily(); });

        btnRepeat.setOnClickListener(v -> {
            PlayerManager.RepeatMode[] modes = PlayerManager.RepeatMode.values();
            int next = (playerManager.getRepeatMode().ordinal() + 1) % modes.length;
            playerManager.setRepeatMode(modes[next]);
            updateRepeatIcon();
        });

        btnShuffle.setOnClickListener(v -> {
            playerManager.setShuffle(!playerManager.isShuffle());
            btnShuffle.setAlpha(playerManager.isShuffle() ? 1.0f : 0.4f);
        });

        btnMute.setOnClickListener(v -> {
            playerManager.setMuted(!playerManager.isMuted());
            btnMute.setImageResource(playerManager.isMuted()
                    ? R.drawable.volume_off_24px
                    : R.drawable.volume_up_24px);
        });

        btnLock.setOnClickListener(v -> setLocked(!controlsLocked));

        if (btnMinimize != null) {
            btnMinimize.setOnClickListener(v -> {
                isMinimizing = true;
                finish();
            });
        }

        btnUnlock.setOnClickListener(v -> setLocked(false));

        btnAspect.setOnClickListener(v -> cycleAspectMode());
        btnOrientation.setOnClickListener(v -> cycleOrientation());

        if (btnPip != null) {
            btnPip.setOnClickListener(v -> enterPip());
        }

        btnCast.setOnClickListener(v -> showCastDialog());
        btnSettings.setOnClickListener(v -> showVideoOptions());

        btnQueue.setOnClickListener(v -> toggleQueue());
    }

    private boolean pipSupported() {
        return PipSupport.isSupported(Build.VERSION.SDK_INT,
                getPackageManager().hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE));
    }

    private boolean isInPipMode() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode();
    }

    private void updatePipButton() {
        if (btnPip == null) return;
        MediaItem item = playerManager.getCurrentItem();
        boolean video = item != null && item.isVideo;
        btnPip.setVisibility(pipSupported() && video ? View.VISIBLE : View.GONE);
    }

    private void enterPip() {
        if (!pipSupported()) return;
        MediaItem item = playerManager.getCurrentItem();
        if (item == null || !item.isVideo) return;
        try {
            int[] aspect = PipSupport.aspectRatio(videoW, videoH);
            PictureInPictureParams params = new PictureInPictureParams.Builder()
                    .setAspectRatio(new Rational(aspect[0], aspect[1]))
                    .setActions(buildPipActions())
                    .build();
            // Set the flag before the transition: player callbacks can fire
            // while the system still reports full-screen mode.
            pipActive = true;
            if (enterPictureInPictureMode(params)) {
                setPipUi(true);
            } else {
                pipActive = false;
            }
        } catch (Exception e) {
            pipActive = false;
            Log.w("MediaPlayerPip", "PiP transition failed", e);
        }
    }

    /** Hides the player chrome for the small window, restores it for full screen. */
    private void setPipUi(boolean inPip) {
        pipActive = inPip;
        if (inPip) {
            registerPipReceiver();
            autoHideHandler.removeCallbacks(autoHideRunnable);
            autoHideHandler.removeCallbacks(autoHideUnlockRunnable);
            toolbar.setVisibility(View.GONE);
            controlsContainer.setVisibility(View.GONE);
            queueList.setVisibility(View.GONE);
            btnUnlock.setVisibility(View.GONE);
            updateSideControlsVisibility();
            updatePipActions();
        } else {
            unregisterPipReceiver();
            updateUIForCurrentItem();
            showControls();
            applySystemBars();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        // System bars can reappear after transient reveal or when returning
        // from another screen; re-apply immersive mode whenever we regain focus.
        if (hasFocus) applySystemBars();
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (autoEnterPip && pipSupported() && playerManager.isPlayingVideo()
                && playerManager.getState() == PlayerManager.PlayState.PLAYING) {
            enterPip();
        }
    }

    @Override
    public void onPictureInPictureModeChanged(boolean inPip, @NonNull Configuration newConfig) {
        super.onPictureInPictureModeChanged(inPip, newConfig);
        setPipUi(inPip);
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // The activity handles orientation changes itself (configChanges).
        // Re-apply the requested orientation and immersive bars, then let the
        // surface re-fit to the new container dimensions.
        applyOrientation();
        applySystemBars();
        if (videoContainer != null) videoContainer.post(this::fitVideo);
    }

    private void setupSeekBar() {
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean u) {
                if (u) {
                    int dur = playerManager.getDuration();
                    if (dur > 0) currentTime.setText(formatTime((long) p * dur / 1000));
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { userIsSeeking = true; }
            @Override public void onStopTrackingTouch(SeekBar sb) {
                int dur = playerManager.getDuration();
                if (dur > 0) playerManager.seekTo(sb.getProgress() * dur / 1000);
                userIsSeeking = false;
                showControlsTemporarily();
            }
        });
        android.content.res.ColorStateList seekAccent =
                android.content.res.ColorStateList.valueOf(Color.parseColor("#4A90E2"));
        seekBar.setProgressTintList(seekAccent);
        seekBar.setThumbTintList(seekAccent);

        btnSetA.setOnClickListener(v -> {
            int pos = playerManager.getCurrentPosition();
            playerManager.setABRepeat(pos, playerManager.getABRepeatB() >= 0 ? playerManager.getABRepeatB() : pos);
            btnSetA.setText("A:" + formatTime(pos));
            abRepeatBar.setVisibility(View.VISIBLE);
        });
        btnSetB.setOnClickListener(v -> {
            int pos = playerManager.getCurrentPosition();
            int a = playerManager.getABRepeatA() >= 0 ? playerManager.getABRepeatA() : pos;
            playerManager.setABRepeat(a, pos);
            btnSetB.setText("B:" + formatTime(pos));
            abRepeatBar.setVisibility(View.VISIBLE);
        });
        btnClearAB.setOnClickListener(v -> {
            playerManager.clearABRepeat();
            abRepeatBar.setVisibility(View.GONE);
        });

        speedSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean u) {
                if (u) {
                    float speed = Math.max(0.25f, p / 100f);
                    playerManager.setPlaybackSpeed(speed);
                    speedLabel.setText(String.format("%.1fx", speed));
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });

        volumeSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean u) {
                if (u) playerManager.setVolume(p / 100f, p / 100f);
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });

        setupGestureControls();
    }

    private void setupGestureControls() {
        gestureDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public void onLongPress(@NonNull MotionEvent e) {
                if (!playerManager.isPlayingVideo() || controlsLocked || temporarySpeedActive) return;
                temporarySpeedActive = true;
                temporarySpeedStartY = e.getY();
                temporarySpeedOriginal = playerManager.getPlaybackSpeed();
                float startingSpeed = Math.max(2f, temporarySpeedOriginal);
                temporarySpeedIndex = nearestTemporarySpeedIndex(startingSpeed);
                applyTemporarySpeed();
            }
            @Override
            public boolean onDoubleTap(@NonNull MotionEvent e) {
                if (controlsLocked) return false;
                float screenWidth = getWindow().getDecorView().getWidth();
                if (e.getX() < screenWidth / 3f) {
                    playerManager.skipBackward();
                } else if (e.getX() > screenWidth * 2f / 3f) {
                    playerManager.skipForward();
                } else {
                    playerManager.playPause();
                }
                showControlsTemporarily();
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(@NonNull MotionEvent e) {
                if (playerManager.isPlayingVideo()) {
                    if (controlsLocked) {
                        showUnlockOnly();
                        return true;
                    }
                    if (controlsVisible) hideControls();
                    else showControlsTemporarily();
                }
                return true;
            }

            @Override
            public boolean onFling(MotionEvent e1, @NonNull MotionEvent e2, float vX, float vY) {
                if (controlsLocked) return false;
                float dx = e2.getX() - e1.getX();
                if (Math.abs(dx) > Math.abs(vY * 3) && Math.abs(dx) > 100) {
                    if (dx > 0) playerManager.skipBackward();
                    else playerManager.skipForward();
                    showControlsTemporarily();
                    return true;
                }
                return false;
            }
        });

        videoContainer.setOnTouchListener((v, event) -> {
            if (controlsLocked) {
                gestureDetector.onTouchEvent(event);
                return true;
            }
            if (velocityTracker == null) {
                velocityTracker = VelocityTracker.obtain();
            }
            velocityTracker.addMovement(event);

            int action = event.getActionMasked();
            switch (action) {
                case MotionEvent.ACTION_DOWN:
                    touchStartX = event.getX();
                    touchStartY = event.getY();
                    seekStartPosition = playerManager.getCurrentPosition();
                    seekTargetPosition = seekStartPosition;
                    isSwipeSeeking = false;
                    break;
                case MotionEvent.ACTION_MOVE:
                    float dx = event.getX() - touchStartX;
                    float dy = event.getY() - touchStartY;
                    if (temporarySpeedActive) {
                        updateTemporarySpeed(event.getY());
                        return true;
                    }
                    if (!isSwipeSeeking) {
                        float touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
                        if (Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.2f) {
                            isSwipeSeeking = true;
                            if (controlsVisible) hideControls();
                            if (seekOverlay != null) seekOverlay.setVisibility(View.VISIBLE);
                        }
                    }
                    if (isSwipeSeeking) {
                        velocityTracker.computeCurrentVelocity(1000);
                        float vx = velocityTracker.getXVelocity();
                        float speedFactor = 1.0f + Math.min(Math.abs(vx) / 600f, 4.0f);
                        int duration = playerManager.getDuration();
                        float screenWidth = Math.max(1, v.getWidth());
                        float progressFraction = (dx / screenWidth) * speedFactor;
                        long deltaMs = (long) (progressFraction * Math.min(duration > 0 ? duration : 300000, 180000));
                        int target = (int) Math.max(0, Math.min(duration > 0 ? duration : Integer.MAX_VALUE, seekStartPosition + deltaMs));
                        seekTargetPosition = target;

                        // Seek MediaPlayer in real-time so the frame at the target time renders on screen
                        playerManager.seekTo(target);

                        if (seekOverlay != null) {
                            seekOverlay.setVisibility(View.VISIBLE);
                            long diffMs = target - seekStartPosition;
                            String sign = diffMs >= 0 ? "+" : "-";
                            long absDiff = Math.abs(diffMs);
                            seekDeltaText.setText(sign + formatTime(absDiff));
                            seekTargetText.setText(formatTime(target) + " / " + formatTime(duration));
                        }
                        return true;
                    }
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (temporarySpeedActive) {
                        restoreTemporarySpeed();
                        if (velocityTracker != null) { velocityTracker.recycle(); velocityTracker = null; }
                        return true;
                    }
                    if (isSwipeSeeking) {
                        isSwipeSeeking = false;
                        if (seekOverlay != null) seekOverlay.setVisibility(View.GONE);
                        playerManager.seekTo(seekTargetPosition);
                        if (action == MotionEvent.ACTION_UP && playerManager.getState() != PlayerManager.PlayState.PLAYING) {
                            playerManager.play();
                        }
                        showControlsTemporarily();
                        if (velocityTracker != null) {
                            velocityTracker.recycle();
                            velocityTracker = null;
                        }
                        return true;
                    }
                    if (velocityTracker != null) {
                        velocityTracker.recycle();
                        velocityTracker = null;
                    }
                    break;
            }

            gestureDetector.onTouchEvent(event);
            return true;
        });
        videoContainer.setClickable(true);
        videoContainer.setFocusable(true);
    }

    private int nearestTemporarySpeedIndex(float speed) {
        int best = 0;
        float distance = Float.MAX_VALUE;
        for (int i = 0; i < temporarySpeeds.length; i++) {
            float d = Math.abs(temporarySpeeds[i] - speed);
            if (d < distance) { distance = d; best = i; }
        }
        return best;
    }

    private void updateTemporarySpeed(float y) {
        int next = Math.round((temporarySpeedStartY - y) / (48f * getResources().getDisplayMetrics().density));
        int bounded = Math.max(0, Math.min(temporarySpeeds.length - 1, temporarySpeedIndex + next));
        if (bounded != temporarySpeedIndex) {
            temporarySpeedIndex = bounded;
            temporarySpeedStartY = y;
            applyTemporarySpeed();
        }
    }

    private void applyTemporarySpeed() {
        float speed = temporarySpeeds[temporarySpeedIndex];
        playerManager.setPlaybackSpeed(speed);
        speedOverlay.setText(String.format(Locale.getDefault(), "%.2fx", speed));
        speedOverlay.setVisibility(View.VISIBLE);
        videoContainer.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
    }

    private void restoreTemporarySpeed() {
        temporarySpeedActive = false;
        speedOverlay.setVisibility(View.GONE);
        playerManager.setPlaybackSpeed(temporarySpeedOriginal);
        updateUIForCurrentItem();
    }

    private void showControls() {
        if (controlsLocked || pipActive || isInPipMode()) return;
        controlsVisible = true;
        toolbar.setVisibility(View.VISIBLE);
        controlsContainer.setVisibility(View.VISIBLE);
        if (playerManager.isPlayingVideo()) {
            autoHideHandler.removeCallbacks(autoHideRunnable);
            autoHideHandler.postDelayed(autoHideRunnable, 3500);
        }
        updateSideControlsVisibility();
    }

    private void hideControls() {
        controlsVisible = false;
        toolbar.setVisibility(View.GONE);
        controlsContainer.setVisibility(View.GONE);
        queueList.setVisibility(View.GONE);
        updateSideControlsVisibility();
        autoHideHandler.removeCallbacks(autoHideRunnable);
        hideUnlock();
    }

    private void showUnlockOnly() {
        controlsVisible = false;
        toolbar.setVisibility(View.GONE);
        controlsContainer.setVisibility(View.GONE);
        queueList.setVisibility(View.GONE);
        updateSideControlsVisibility();
        btnUnlock.setVisibility(View.VISIBLE);
        autoHideHandler.removeCallbacks(autoHideRunnable);
        autoHideHandler.removeCallbacks(autoHideUnlockRunnable);
        autoHideHandler.postDelayed(autoHideUnlockRunnable, 3000);
    }

    private void hideUnlock() {
        autoHideHandler.removeCallbacks(autoHideUnlockRunnable);
        if (btnUnlock != null) btnUnlock.setVisibility(View.GONE);
    }

    private void setLocked(boolean locked) {
        controlsLocked = locked;
        hideUnlock();
        btnLock.setImageResource(locked
                ? R.drawable.lock_24px
                : R.drawable.lock_open_24px);
        btnLock.setColorFilter(locked ? 0xFFFF4444 : 0xFFFFFFFF);
        if (locked) hideControls();
        else showControlsTemporarily();
    }

    private void updateSideControlsVisibility() {
        if (btnLock == null || btnOrientation == null) return;
        int visibility = controlsVisible && playerManager.isPlayingVideo()
                && !pipActive && !isInPipMode() ? View.VISIBLE : View.GONE;
        btnLock.setVisibility(visibility);
        btnOrientation.setVisibility(visibility);
    }

    private void cycleAspectMode() {
        aspectMode = (aspectMode + 1) % 4;
        prefs.edit().putInt("video_aspect_mode", aspectMode).apply();
        fitVideo();
        MpFeedback.show(this, getString(R.string.aspect_mode, aspectName()), null);
        showControlsTemporarily();
    }

    private void cycleOrientation() {
        if (isInPipMode() || pipActive) return;
        if (autoOrient) {
            autoOrient = false;
            prefs.edit().putBoolean("video_auto_orientation", false).apply();
        }
        boolean currentlyLandscape = getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
        orientationMode = currentlyLandscape ? ORIENTATION_PORTRAIT : ORIENTATION_LANDSCAPE;
        prefs.edit().putInt(PREF_ORIENTATION_MODE, orientationMode).apply();
        applyOrientation();
        int messageRes = orientationMode == ORIENTATION_LANDSCAPE
                ? R.string.orientation_landscape
                : orientationMode == ORIENTATION_PORTRAIT
                        ? R.string.orientation_portrait
                        : R.string.orientation_follow;
        MpFeedback.show(this, getString(messageRes), null);
        showControlsTemporarily();
    }

    private String aspectName() {
        switch (aspectMode) {
            case 1: return getString(R.string.aspect_fill);
            case 2: return "16:9";
            case 3: return "4:3";
            default: return getString(R.string.aspect_fit);
        }
    }

    private void applyOrientation() {
        int requested = autoOrient && videoW > 0 && videoH > 0
                ? (videoW >= videoH ? ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                        : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)
                : orientationMode == ORIENTATION_LANDSCAPE
                ? ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                : orientationMode == ORIENTATION_PORTRAIT
                        ? ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        : ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
        setRequestedOrientation(requested);
    }

    /**
     * Immersive playback: hide the status and navigation bars so the video
     * surface fills the entire window. Without this, the bars paint over the
     * screen edges (top and, in landscape, the side) in the light surface
     * color, leaving the "white borders" the user sees around the video.
     * A swipe from the bar edge temporarily reveals them again.
     */
    private void hideSystemBars() {
        if (!forceFullScreen || isFinishing() || isDestroyed() || pipActive || isInPipMode()) return;
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        // Paint the bars (and the window behind them) black, never the light
        // surface color. Even if a bar briefly resurfaces it blends with the
        // video letterbox instead of showing a white strip.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            getWindow().setStatusBarColor(Color.BLACK);
            getWindow().setNavigationBarColor(Color.BLACK);
            getWindow().setBackgroundDrawable(new ColorDrawable(Color.BLACK));
        }
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (controller != null) {
            controller.hide(WindowInsetsCompat.Type.statusBars()
                    | WindowInsetsCompat.Type.navigationBars());
            // Show on swipe but auto-hide again, rather than STICKY which keeps
            // a light bar visible until the next touch.
            controller.setSystemBarsBehavior(
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_BARS_BY_SWIPE);
        }
        clearContentInsetsPadding();
    }

    private void applySystemBars() {
        if (forceFullScreen) {
            hideSystemBars();
            return;
        }
        if (isFinishing() || isDestroyed() || pipActive || isInPipMode()) return;
        WindowCompat.setDecorFitsSystemWindows(getWindow(), true);
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (controller != null) {
            controller.show(WindowInsetsCompat.Type.statusBars()
                    | WindowInsetsCompat.Type.navigationBars());
        }
        View content = getWindow().getDecorView().findViewById(android.R.id.content);
        if (content != null) ViewCompat.setOnApplyWindowInsetsListener(content, null);
    }

    /**
     * BaseActivity pads the content view by the system-bar insets so normal
     * screens avoid the bars. After hiding the bars, many devices (gesture
     * navigation, transient bars, display cutout) still report non-zero insets,
     * so that padding survives and reveals the light window background as the
     * "white borders". Take over the insets listener here and keep padding at
     * zero for the whole playback session, regardless of what insets report.
     */
    private void clearContentInsetsPadding() {
        View content = getWindow().getDecorView().findViewById(android.R.id.content);
        if (content == null) return;
        ViewCompat.setOnApplyWindowInsetsListener(content, (v, insets) -> {
            v.setPadding(0, 0, 0, 0);
            // Consume so no child re-applies the system-bar padding.
            return WindowInsetsCompat.CONSUMED;
        });
        content.setPadding(0, 0, 0, 0);
        ViewCompat.requestApplyInsets(content);
    }

    private void fitVideo() {
        if (videoW <= 0 || videoH <= 0 || surfaceView == null || videoContainer == null) return;
        if (videoContainer.getVisibility() != View.VISIBLE || !playerManager.isPlayingVideo()) return;
        int cw = videoContainer.getWidth();
        int ch = videoContainer.getHeight();
        if (cw <= 0 || ch <= 0) {
            if (fitRetryCount++ < 20) videoContainer.postDelayed(this::fitVideo, 100);
            return;
        }
        fitRetryCount = 0;
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) surfaceView.getLayoutParams();
        if (aspectMode == 1) {
            params.width = FrameLayout.LayoutParams.MATCH_PARENT;
            params.height = FrameLayout.LayoutParams.MATCH_PARENT;
        } else {
            float target = aspectMode == 2 ? 16f / 9f : aspectMode == 3 ? 4f / 3f : (float) videoW / videoH;
            float containerRatio = (float) cw / ch;
            if (target > containerRatio) {
                params.width = FrameLayout.LayoutParams.MATCH_PARENT;
                params.height = (int) (cw / target);
            } else {
                params.height = FrameLayout.LayoutParams.MATCH_PARENT;
                params.width = (int) (ch * target);
            }
        }
        surfaceView.setLayoutParams(params);
    }

    private void showControlsTemporarily() {
        showControls();
    }

    private void toggleQueue() {
        if (queueList.getVisibility() == View.VISIBLE) {
            queueList.setVisibility(View.GONE);
            showControlsTemporarily();
        } else {
            queueList.setVisibility(View.VISIBLE);
            if (!controlsVisible) showControlsTemporarily();
        }
    }

    private void updateRepeatIcon() {
        switch (playerManager.getRepeatMode()) {
            case OFF:
                btnRepeat.setAlpha(0.4f);
                btnRepeat.setImageResource(R.drawable.repeat_24px);
                break;
            case ONE:
                btnRepeat.setAlpha(1.0f);
                btnRepeat.setImageResource(R.drawable.repeat_one_24px);
                break;
            case ALL:
                btnRepeat.setAlpha(1.0f);
                btnRepeat.setImageResource(R.drawable.repeat_on_24px);
                break;
        }
    }

    private void setupVideoSurface() {
        surfaceView.getHolder().addCallback(this);
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        playerManager.setSurface(holder.getSurface());
        if (playerManager.getState() == PlayerManager.PlayState.ERROR || playerManager.getState() == PlayerManager.PlayState.STOPPED) {
            playerManager.play();
        }
        surfaceView.post(this::fitVideo);
    }

    @Override public void surfaceChanged(@NonNull SurfaceHolder holder, int format, int width, int height) {
        fitVideo();
    }
    @Override public void surfaceDestroyed(@NonNull SurfaceHolder holder) {
        // The Surface is released even during a configuration change.
        // Keep it and the next play() passes a released Surface to MediaPlayer.
        playerManager.setSurface(null);
    }

    private void setupQueueList() {
        queueList.setLayoutManager(new LinearLayoutManager(this));
        updateQueueAdapter();
        queueList.setVisibility(View.GONE);
    }

    private void updateQueueAdapter() {
        queueAdapter = new PlayerQueueAdapter(playerManager.getQueue(), playerManager.getCurrentIndex(),
                new PlayerQueueAdapter.OnItemClickListener() {
                    @Override public void onItemClick(int index) {
                        playerManager.addAndPlay(index);
                        queueList.setVisibility(View.GONE);
                        showControlsTemporarily();
                    }
                    @Override public void onRemoveClick(int index) {
                        playerManager.removeFromQueue(index);
                        updateQueueAdapter();
                    }
                });
        queueList.setAdapter(queueAdapter);
    }

    @Override
    public void onStateChanged(PlayerManager.PlayState newState) {
        AppExecutors.runOnUiIfAlive(MediaPlayerActivity.this, () -> {
            updatePlayPauseIcon();
            updatePipActions();
            switch (newState) {
                case PLAYING:
                    errorMessage.setVisibility(View.GONE);
                    bufferingIndicator.setVisibility(View.GONE);
                    showControlsTemporarily();
                    break;
                case PREPARING:
                    bufferingIndicator.setVisibility(View.VISIBLE);
                    break;
                case ERROR:
                    bufferingIndicator.setVisibility(View.GONE);
                    errorMessage.setVisibility(View.VISIBLE);
                    errorMessage.setText(R.string.playback_error);
                    showControls();
                    offerSoftwareDecoder();
                    break;
                case ENDED:
                    break;
                default: break;
            }
            updateQueueAdapter();
        });
    }

    private void updatePlayPauseIcon() {
        PlayerManager.PlayState s = playerManager.getState();
        btnPlayPause.setImageResource(s == PlayerManager.PlayState.PLAYING ? R.drawable.pause_24px : R.drawable.ic_start);
    }

    @Override
    public void onProgress(int position, int duration) {
        if (playerManager.isPlayingVideo()) {
            if (!playerManager.isUIVisible() || pipActive || isInPipMode()) return;
            long now = android.os.SystemClock.elapsedRealtime();
            if (now - lastVisibleVideoProgressUpdate < 500) return;
            lastVisibleVideoProgressUpdate = now;
        }
        AppExecutors.runOnUiIfAlive(MediaPlayerActivity.this, () -> {
            currentTime.setText(formatTime(position));
            totalTime.setText(formatTime(duration));
            if (!userIsSeeking && duration > 0) {
                seekBar.setProgress((int) ((long) position * 1000 / duration));
            }
            if (playerManager.hasABRepeat()) {
                int ab = (int) ((long) position * 1000 / Math.max(duration, 1));
                ((SeekBar) findViewById(R.id.abSeekBar)).setProgress(ab);
            }
        });
    }

    @Override
    public void onMediaItemChanged(MediaItem item) {
        AppExecutors.runOnUiIfAlive(MediaPlayerActivity.this, () -> {
            if (item != null && item.isVideo) {
                loopCurrentVideo = prefs.getBoolean("video_loop_playback",
                        playerManager.getRepeatMode() == PlayerManager.RepeatMode.ONE);
                playerManager.setRepeatMode(loopCurrentVideo
                        ? PlayerManager.RepeatMode.ONE : PlayerManager.RepeatMode.OFF);
                boolean shuffle = prefs.getBoolean("video_random_playback", playerManager.isShuffle());
                playerManager.setShuffle(shuffle);
                playerManager.setVideoAutoplayNext(prefs.getBoolean("video_autoplay_next", true));
            }
            updateUIForCurrentItem();
            updateQueueAdapter();
            startService(new Intent(this, MusicService.class));
        });
    }

    private void updateUIForCurrentItem() {
        MediaItem item = playerManager.getCurrentItem();
        if (item == null) return;

        boolean isVideo = item.isVideo;
        if (toolbar != null) {
            String filename = item.path == null ? item.title : new File(item.path).getName();
            toolbar.setTitle(filename == null ? getString(R.string.media_unknown) : filename);
        }
        videoContainer.setVisibility(isVideo ? View.VISIBLE : View.GONE);
        artworkContainer.setVisibility(isVideo ? View.GONE : View.VISIBLE);
        updatePipButton();
        updatePipActions();
        updateSideControlsVisibility();

        if (isVideo) {
            showControlsTemporarily();
        } else {
            showControls();
        }

        if (!isVideo) {
            trackTitle.setText(item.title != null ? item.title : getString(R.string.media_unknown));
            trackArtist.setText(item.artist != null ? item.artist : getString(R.string.music_unknown_artist));
            trackAlbum.setText(item.album != null ? item.album : "");

            if (item.path != null) {
                MediaMetadataRetriever mmr = new MediaMetadataRetriever();
                try {
                    mmr.setDataSource(this, item.uri);
                    Bitmap artBmp = BitmapUtils.decodeSampled(mmr.getEmbeddedPicture(), 1024);
                    if (artBmp != null) artworkView.setImageBitmap(artBmp);
                    else artworkView.setImageResource(android.R.drawable.ic_menu_gallery);
                } catch (Exception e) {
                    artworkView.setImageResource(android.R.drawable.ic_menu_gallery);
                } finally {
                    try { mmr.release(); } catch (Exception ignored) {}
                }
            }
        }

        updateKeepScreenOn();
        updateRepeatIcon();
        updatePlayPauseIcon();
        btnShuffle.setAlpha(playerManager.isShuffle() ? 1.0f : 0.4f);

        int vol = Math.round(playerManager.isMuted() ? 0 : 100);
        volumeSeekBar.setProgress(vol);

        float speed = playerManager.getPlaybackSpeed();
        speedSeekBar.setProgress((int) (speed * 100));
        speedLabel.setText(String.format("%.1fx", speed));
    }

    private void updateControlsState() {
        PlayerManager.PlayState state = playerManager.getState();
        boolean enabled = state != PlayerManager.PlayState.IDLE && state != PlayerManager.PlayState.STOPPED;
        controlsContainer.setEnabled(enabled);
    }

    private void updateKeepScreenOn() {
        if (playerManager.isPlayingVideo() || playerManager.isKeepScreenOn()) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    @Override
    public void onError(String message) {
        AppExecutors.runOnUiIfAlive(MediaPlayerActivity.this, () -> {
            errorMessage.setVisibility(View.VISIBLE);
            errorMessage.setText(message);
            showControls();
        });
    }

    @Override
    public void onBufferUpdate(int percent) {
        AppExecutors.runOnUiIfAlive(MediaPlayerActivity.this, () -> {
            if (percent < 100) {
                bufferingIndicator.setVisibility(View.VISIBLE);
                bufferingIndicator.setText(getString(R.string.buffering, percent));
            } else {
                bufferingIndicator.setVisibility(View.GONE);
            }
        });
    }

    @Override
    public void onSoftwareDecoderSuggested(MediaItem item) {
        AppExecutors.runOnUiIfAlive(MediaPlayerActivity.this, this::offerSoftwareDecoder);
    }

    @Override
    public void onVideoSizeChanged(int width, int height) {
        AppExecutors.runOnUiIfAlive(MediaPlayerActivity.this, () -> {
            if (width > 0 && height > 0) {
                videoW = width;
                videoH = height;
                if (autoOrient && !isInPipMode()) applyOrientation();
                updatePipButton();
                fitVideo();
            }
        });
    }

    @Override
    public void onSubtitleCue(String text) {
        AppExecutors.runOnUiIfAlive(MediaPlayerActivity.this, () -> {
            if (subtitleView == null) return;
            if (text == null || text.isEmpty()) {
                subtitleView.setVisibility(View.GONE);
            } else {
                // Multi-line cues: TextView handles \n natively.
                subtitleView.setText(text);
                subtitleView.setVisibility(View.VISIBLE);
            }
        });
    }

    /** Applies persisted subtitle style (size/color/bold/background). */
    private void applySubtitleStyle() {
        if (subtitleView == null) return;
        int sizeSp = prefs.getInt("subtitle_text_size", 18);
        int color = prefs.getInt("subtitle_text_color", Color.WHITE);
        boolean bold = prefs.getBoolean("subtitle_bold", true);
        int bgMode = prefs.getInt("subtitle_bg", 0);
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, Math.max(10, Math.min(40, sizeSp)));
        subtitleView.setTextColor(color);
        subtitleView.setTypeface(null, bold ? Typeface.BOLD : Typeface.NORMAL);
        subtitleView.setShadowLayer(3f, 1f, 1f, Color.BLACK);
        switch (bgMode) {
            case 1:
                subtitleView.setBackgroundColor(0x99000000);
                break;
            case 2:
                subtitleView.setBackgroundColor(0xFF000000);
                break;
            default:
                subtitleView.setBackgroundColor(Color.TRANSPARENT);
                break;
        }
        subtitleView.setPadding(16, 4, 16, 4);
    }

    @Override
    public void onSubtitleTracksChanged() {
        // Track list is read when the dialog opens; nothing to refresh here.
    }

    private void showSubtitlesDialog() {
        MediaItem item = playerManager.getCurrentItem();
        if (item == null || !item.isVideo) return;
        List<PlayerManager.SubtitleTrack> tracks = playerManager.getSubtitleTracks();
        List<String> labels = new ArrayList<>();
        List<Integer> indices = new ArrayList<>();
        String active = playerManager.getActiveSubtitleLabel();
        labels.add(getString(R.string.subtitles_off)
                + (!playerManager.isSubtitlesEnabled() || active == null ? " ●" : ""));
        indices.add(-1);
        for (PlayerManager.SubtitleTrack t : tracks) {
            String mark = playerManager.isSubtitlesEnabled() && t.label != null
                    && t.label.equals(active) ? " ●" : "";
            String detail = t.external && t.playerTrackIndex == PlayerManager.EXTERNAL_TRACK_INDEX
                    ? " (" + playerManager.getExternalCueCount() + ")" : "";
            labels.add((t.external ? getString(R.string.subtitle_external_prefix) + " " : "")
                    + t.label + detail + mark);
            indices.add(t.playerTrackIndex);
        }
        labels.add(getString(R.string.load_external_subtitles));
        indices.add(-2);
        labels.add(getString(R.string.subtitle_settings));
        indices.add(-3);
        AlertDialog subtitlesDialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.subtitles)
                .setItems(labels.toArray(new String[0]), (d, which) -> {
                    int idx = indices.get(which);
                    if (idx == -1) {
                        playerManager.setSubtitlesEnabled(false);
                    } else if (idx == -2) {
                        pickExternalSubtitle(item);
                    } else if (idx == -3) {
                        showSubtitleSettings();
                    } else {
                        playerManager.setSubtitlesEnabled(true);
                        playerManager.selectSubtitleTrack(idx);
                    }
                }));
        applyChrome(subtitlesDialog);
    }

    private void showSubtitleSettings() {
        final String[] delayLabel = {getString(
                R.string.subtitle_delay_value, playerManager.getSubtitleDelayMs())};
        final String[] sizeLabel = {getString(
                R.string.subtitle_size_value, prefs.getInt("subtitle_text_size", 18))};
        final String[] colorLabel = {colorName(prefs.getInt("subtitle_text_color", Color.WHITE))};
        final String[] bgLabel = {bgName(prefs.getInt("subtitle_bg", 0))};
        final List<String> labels = new ArrayList<>();
        final List<Integer> actions = new ArrayList<>();
        rebuildSubtitleSettings(labels, actions, delayLabel, sizeLabel, colorLabel, bgLabel);
        final AlertDialog dlg = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.subtitle_settings)
                .setItems(labels.toArray(new String[0]), null));
        applyChrome(dlg);
        dlg.getListView().setOnItemClickListener((parent, view, position, id) -> {
            onSubtitleSettingClicked(actions.get(position), dlg,
                    delayLabel, sizeLabel, colorLabel, bgLabel, labels, actions);
        });
    }

    private void rebuildSubtitleSettings(List<String> labels, List<Integer> actions,
            String[] delayLabel, String[] sizeLabel, String[] colorLabel, String[] bgLabel) {
        labels.clear();
        actions.clear();
        labels.add((playerManager.isSubtitlesEnabled() ? "✓ " : "")
                + getString(R.string.subtitle_enable));
        actions.add(0);
        labels.add((playerManager.isSubtitleAutoLoad() ? "✓ " : "")
                + getString(R.string.subtitle_autoload)
                + " — " + getString(R.string.subtitle_autoload_summary));
        actions.add(1);
        labels.add(getString(R.string.subtitle_delay) + ": " + delayLabel[0]);
        actions.add(2);
        labels.add(getString(R.string.subtitle_size) + ": " + sizeLabel[0]);
        actions.add(5);
        labels.add(getString(R.string.subtitle_color) + ": " + colorLabel[0]);
        actions.add(6);
        labels.add((prefs.getBoolean("subtitle_bold", true) ? "✓ " : "")
                + getString(R.string.subtitle_bold));
        actions.add(7);
        labels.add(getString(R.string.subtitle_background) + ": " + bgLabel[0]);
        actions.add(8);
    }

    private void onSubtitleSettingClicked(int action,
            AlertDialog dlg, String[] delayLabel,
            String[] sizeLabel, String[] colorLabel, String[] bgLabel,
            List<String> labels, List<Integer> actions) {
        if (action == 0) {
            playerManager.setSubtitlesEnabled(!playerManager.isSubtitlesEnabled());
        } else if (action == 1) {
            playerManager.setSubtitleAutoLoad(!playerManager.isSubtitleAutoLoad());
        } else if (action == 2) {
            showDelayPicker(() -> {
                delayLabel[0] = getString(R.string.subtitle_delay_value,
                        playerManager.getSubtitleDelayMs());
                try {
                    if (dlg.isShowing()) dlg.dismiss();
                } catch (Exception ignored) {
                }
                showSubtitleSettings();
            });
            return;
        } else if (action == 5) {
            int[] sizes = {14, 16, 18, 22, 26, 32};
            int cur = prefs.getInt("subtitle_text_size", 18);
            int next = sizes[0];
            for (int i = 0; i < sizes.length; i++) {
                if (sizes[i] == cur) {
                    next = sizes[(i + 1) % sizes.length];
                    break;
                }
            }
            prefs.edit().putInt("subtitle_text_size", next).apply();
            sizeLabel[0] = getString(R.string.subtitle_size_value, next);
            applySubtitleStyle();
        } else if (action == 6) {
            int cur = prefs.getInt("subtitle_text_color", Color.WHITE);
            int next = cur == Color.WHITE ? Color.YELLOW
                    : cur == Color.YELLOW ? Color.CYAN : Color.WHITE;
            prefs.edit().putInt("subtitle_text_color", next).apply();
            colorLabel[0] = colorName(next);
            applySubtitleStyle();
        } else if (action == 7) {
            boolean b = !prefs.getBoolean("subtitle_bold", true);
            prefs.edit().putBoolean("subtitle_bold", b).apply();
            applySubtitleStyle();
        } else if (action == 8) {
            int next = (prefs.getInt("subtitle_bg", 0) + 1) % 3;
            prefs.edit().putInt("subtitle_bg", next).apply();
            bgLabel[0] = bgName(next);
            applySubtitleStyle();
        }
        rebuildSubtitleSettings(labels, actions, delayLabel, sizeLabel, colorLabel, bgLabel);
        delayLabel[0] = getString(R.string.subtitle_delay_value,
                playerManager.getSubtitleDelayMs());
        dlg.getListView().setAdapter(new ArrayAdapter<>(dlg.getContext(),
                android.R.layout.select_dialog_item, labels.toArray(new String[0])));
        applyListChrome(dlg.getListView());
    }

    private String colorName(int color) {
        if (color == Color.YELLOW) return getString(R.string.subtitle_color_yellow);
        if (color == Color.CYAN) return getString(R.string.subtitle_color_cyan);
        return getString(R.string.subtitle_color_white);
    }

    private String bgName(int mode) {
        if (mode == 1) return getString(R.string.subtitle_bg_semi);
        if (mode == 2) return getString(R.string.subtitle_bg_black);
        return getString(R.string.subtitle_bg_none);
    }

    /** Delay stepper dialog (-/+100ms, reset). */
    private void showDelayPicker(Runnable onChanged) {
        String[] items = {getString(R.string.subtitle_delay_minus),
                getString(R.string.subtitle_delay_plus),
                getString(R.string.subtitle_delay_reset)};
        AlertDialog delayDialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(getString(R.string.subtitle_delay) + ": "
                        + getString(R.string.subtitle_delay_value,
                                playerManager.getSubtitleDelayMs()))
                .setItems(items, (d, which) -> {
                    int cur = playerManager.getSubtitleDelayMs();
                    if (which == 0) playerManager.setSubtitleDelayMs(cur - 100);
                    else if (which == 1) playerManager.setSubtitleDelayMs(cur + 100);
                    else playerManager.setSubtitleDelayMs(0);
                    onChanged.run();
                }));
        applyChrome(delayDialog);
    }

    private void pickExternalSubtitle(MediaItem item) {
        try {
            FilePickerDialog.Properties props2 = new FilePickerDialog.Properties();
            props2.selection_mode = FilePickerDialog.SINGLE_MODE;
            props2.selection_type = FilePickerDialog.FILE_SELECT;
            String logicalVideo = PrivilegeManager.Staging.originOf(item.path);
            if (logicalVideo == null || !logicalVideo.startsWith("/")) logicalVideo = item.path;
            File videoDir = logicalVideo != null ? new File(logicalVideo).getParentFile() : null;
            File root = Environment.getExternalStorageDirectory();
            props2.root = root;
            boolean elevatedDir = false;
            try {
                elevatedDir = videoDir != null && PrivilegeManager.Files.isDirectory(
                        this, videoDir.getAbsolutePath());
            } catch (Exception ignored) {
            }
            props2.offset = videoDir != null && (videoDir.isDirectory() || elevatedDir)
                    ? videoDir : root;
            props2.extensions = SubtitleUtil.getSupportedExtensions();
            props2.preferenceKey = "media_player_subtitles";
            FilePickerDialog picker = new FilePickerDialog(this, props2);
            picker.setTitle(getString(R.string.load_external_subtitles));
            picker.setDialogSelectionListener(files -> {
                if (files == null || files.length == 0 || files[0] == null) return;
                if (playerManager.setExternalSubtitle(files[0])) {
                    MpFeedback.show(this, getString(R.string.subtitle_loaded,
                            new File(files[0]).getName()), null);
                    showControlsTemporarily();
                } else {
                    MpFeedback.show(this, getString(R.string.subtitle_unsupported), null);
                }
            });
            picker.show();
        } catch (Exception e) {
            MpFeedback.show(this, getString(R.string.subtitle_unsupported), null);
        }
    }

    // Inflated dialog title/message/buttons/list rows bypass the activity
    // inflater's app-font factory, so apply it explicitly. No-op without
    // a custom font.
    private static void applyChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
        if (dialog.getListView() != null) applyListChrome(dialog.getListView());
    }

    private static void applyListChrome(View root) {
        if (root instanceof TextView text) AppFont.applyTo(text);
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                applyListChrome(group.getChildAt(i));
            }
        }
    }

    private void styleDarkChoiceDialog(AlertDialog dialog) {
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                    new ColorDrawable(Color.parseColor("#FF282828")));
        }
        TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
        if (title != null) title.setTextColor(Color.parseColor("#FFE0E0E0"));
        ListView list = dialog.getListView();
        if (list != null) {
            list.setBackgroundColor(Color.parseColor("#FF282828"));
            list.post(() -> {
                for (int i = 0; i < list.getChildCount(); i++) {
                    styleDarkChoiceText(list.getChildAt(i));
                }
            });
        }
    }

    private void styleDarkChoiceText(View view) {
        if (view instanceof TextView text) {
            text.setTextColor(Color.parseColor("#FFE0E0E0"));
            AppFont.applyTo(text);
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                styleDarkChoiceText(group.getChildAt(i));
            }
        }
    }

    private void showVideoOptions() {
        if (optionsDialog != null && optionsDialog.isShowing()) return;
        com.google.android.material.dialog.MaterialAlertDialogBuilder builder =
                BaseDialog.builder(this).setTitle(R.string.player_options);
        Context context = builder.getContext();
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(6), dp(18), dp(12));
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.addView(content);

        addOptionSection(content, context, R.string.display);
        addOptionSwitch(content, context, R.string.force_full_screen, forceFullScreen, checked -> {
            forceFullScreen = checked;
            prefs.edit().putBoolean("video_force_full_screen", checked).apply();
            applySystemBars();
        });
        addOptionSwitch(content, context, R.string.stretch_to_fill, aspectMode == 1, checked -> {
            aspectMode = checked ? 1 : 0;
            prefs.edit().putInt("video_aspect_mode", aspectMode).apply();
            fitVideo();
        });
        addOptionAction(content, context, R.string.aspect_ratio, aspectName(), () -> {
            dismissOptions();
            cycleAspectMode();
        });
        addOptionSwitch(content, context, R.string.adapt_orientation, autoOrient, checked -> {
            autoOrient = checked;
            prefs.edit().putBoolean("video_auto_orientation", checked).apply();
            applyOrientation();
        });
        com.google.android.material.materialswitch.MaterialSwitch cutoutToggle =
                addOptionSwitch(content, context, R.string.extend_into_cutout, extendIntoCutout, checked -> {
            extendIntoCutout = checked;
            prefs.edit().putBoolean("video_extend_cutout", checked).apply();
            applyCutoutMode();
        });
        cutoutToggle.setEnabled(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P);
        addOptionSwitch(content, context, R.string.auto_enter_pip, autoEnterPip, checked -> {
            autoEnterPip = checked;
            prefs.edit().putBoolean("video_auto_pip", checked).apply();
            updatePipActions();
        });

        addOptionSection(content, context, R.string.playback);
        addOptionSwitch(content, context, R.string.loop_current_video, loopCurrentVideo, checked -> {
            loopCurrentVideo = checked;
            prefs.edit().putBoolean("video_loop_playback", checked).apply();
            playerManager.setRepeatMode(checked
                    ? PlayerManager.RepeatMode.ONE : PlayerManager.RepeatMode.OFF);
            updateRepeatIcon();
        });
        addOptionSwitch(content, context, R.string.random_video_playback, playerManager.isShuffle(), checked -> {
            prefs.edit().putBoolean("video_random_playback", checked).apply();
            playerManager.setShuffle(checked);
            btnShuffle.setAlpha(checked ? 1f : 0.4f);
        });
        addOptionSwitch(content, context, R.string.autoplay_next_video,
                playerManager.isVideoAutoplayNext(), checked -> {
                    playerManager.setVideoAutoplayNext(checked);
                    prefs.edit().putBoolean("video_autoplay_next", checked).apply();
                });
        addOptionAction(content, context, R.string.sleep_timer, sleepTimerLabel(), () -> {
            dismissOptions();
            showSleepTimerChoices();
        });
        addOptionAction(content, context, R.string.playback_speed, null, null);
        content.addView(createPlaybackSpeedRow(context));

        addOptionSection(content, context, R.string.tracks);
        addOptionAction(content, context, R.string.audio_track, audioTrackLabel(),
                () -> {
                    dismissOptions();
                    showAudioTrackChoices();
                });
        addOptionAction(content, context, R.string.subtitle_track, subtitleTrackLabel(),
                () -> {
                    dismissOptions();
                    openSubtitleChoices();
                });

        addOptionSection(content, context, R.string.player_options);
        addOptionSwitch(content, context, R.string.mute, playerManager.isMuted(), checked -> {
            playerManager.setMuted(checked);
            btnMute.setImageResource(checked
                    ? R.drawable.volume_off_24px : R.drawable.volume_up_24px);
        });
        addOptionSlider(content, context, R.string.audio_volume);
        addOptionAction(content, context, R.string.open_queue, null, () -> {
            dismissOptions();
            toggleQueue();
        });
        addOptionAction(content, context, R.string.advanced_player_settings, null, () -> {
            dismissOptions();
            showPlayerSettings();
        });
        addOptionAction(content, context, R.string.minimize_player, null, () -> {
            dismissOptions();
            isMinimizing = true;
            finish();
        });

        builder.setView(scroll);
        optionsDialog = builder.create();
        showDarkBottomDialog(optionsDialog, scroll);
        optionsDialog.setOnDismissListener(dialog -> optionsDialog = null);
    }

    private void dismissOptions() {
        if (optionsDialog != null) optionsDialog.dismiss();
    }

    private void addOptionSection(LinearLayout parent, Context context, int labelRes) {
        TextView title = new TextView(context);
        title.setText(labelRes);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        title.setTextColor(MaterialColors.getColor(
                context, com.google.android.material.R.attr.colorPrimary, 0xFF4A90E2));
        title.setPadding(0, dp(12), 0, dp(3));
        AppFont.applyTo(title);
        parent.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private com.google.android.material.materialswitch.MaterialSwitch addOptionSwitch(
            LinearLayout parent, Context context, int labelRes, boolean checked,
            MpFields.ValueListener<Boolean> listener) {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(48));
        TextView label = new TextView(context);
        label.setText(labelRes);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        label.setTextColor(MaterialColors.getColor(
                context, com.google.android.material.R.attr.colorOnSurface, Color.WHITE));
        label.setMaxLines(2);
        AppFont.applyTo(label);
        row.addView(label, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        com.google.android.material.materialswitch.MaterialSwitch control =
                MpFields.switchControl(context, null, checked, listener);
        control.setContentDescription(context.getString(labelRes));
        row.addView(control);
        parent.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return control;
    }

    private void addOptionAction(LinearLayout parent, Context context, int labelRes,
                                 @Nullable String value, @Nullable Runnable action) {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(48));
        row.setOrientation(LinearLayout.HORIZONTAL);
        TextView label = new TextView(context);
        label.setText(labelRes);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        label.setTextColor(MaterialColors.getColor(
                context, com.google.android.material.R.attr.colorOnSurface, Color.WHITE));
        AppFont.applyTo(label);
        row.addView(label, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, value == null ? 1f : 0.62f));
        if (value != null) {
            TextView detail = new TextView(context);
            detail.setText(value);
            detail.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            detail.setTextColor(MaterialColors.getColor(
                    context, com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF9A9A9A));
            detail.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            detail.setMaxLines(1);
            detail.setEllipsize(TextUtils.TruncateAt.END);
            AppFont.applyTo(detail);
            row.addView(detail, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 0.38f));
        }
        row.setContentDescription(context.getString(labelRes)
                + (value == null ? "" : ", " + value));
        row.setClickable(action != null);
        if (action != null) {
            TypedValue out = new TypedValue();
            context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, out, true);
            row.setBackgroundResource(out.resourceId);
            row.setOnClickListener(v -> action.run());
        }
        parent.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private View createPlaybackSpeedRow(Context context) {
        android.widget.HorizontalScrollView horizontal = new android.widget.HorizontalScrollView(context);
        horizontal.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        float[] speeds = {0.5f, 1f, 1.25f, 1.5f, 2f, 3f};
        for (float speed : speeds) {
            String label = speed == 1f ? "1.0" : speed == 1.25f ? "1.25" : String.valueOf(speed);
            MaterialButton button = UiButtons.create(context, label, UiButtons.Variant.TEXT);
            button.setMinWidth(dp(52));
            button.setContentDescription(getString(R.string.speed_value, label));
            button.setOnClickListener(v -> {
                playerManager.setPlaybackSpeed(speed);
                speedSeekBar.setProgress(Math.round(speed * 100));
                speedLabel.setText(String.format(Locale.getDefault(), "%.2fx", speed));
                refreshSpeedRow(row, speed);
            });
            row.addView(button, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        refreshSpeedRow(row, playerManager.getPlaybackSpeed());
        horizontal.addView(row);
        return horizontal;
    }

    private void refreshSpeedRow(LinearLayout row, float speed) {
        int accent = Color.parseColor("#4A90E2");
        for (int i = 0; i < row.getChildCount(); i++) {
            MaterialButton button = (MaterialButton) row.getChildAt(i);
            float value = Float.parseFloat(button.getText().toString());
            boolean selected = Math.abs(value - speed) < 0.01f;
            button.setTextColor(selected ? Color.WHITE : MaterialColors.getColor(
                    button, com.google.android.material.R.attr.colorOnSurface, Color.WHITE));
            button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    selected ? accent : Color.TRANSPARENT));
        }
    }

    private void addOptionSlider(LinearLayout parent, Context context, int labelRes) {
        TextView label = new TextView(context);
        label.setText(labelRes);
        label.setTextColor(MaterialColors.getColor(
                context, com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF9A9A9A));
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        AppFont.applyTo(label);
        parent.addView(label);
        SeekBar volume = new SeekBar(context);
        volume.setMax(100);
        volume.setProgress(playerManager.isMuted() ? 0 : 100);
        volume.setContentDescription(context.getString(labelRes));
        volume.setMinimumHeight(dp(48));
        volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                if (fromUser) playerManager.setVolume(value / 100f, value / 100f);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        parent.addView(volume, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void showDarkBottomDialog(AlertDialog dialog, View body) {
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        if (dialog.getWindow() == null) return;
        // The requested charcoal scrim remains legible over bright video frames.
        GradientDrawable surface = new GradientDrawable();
        surface.setColor(Color.parseColor("#CC1E1E1E"));
        surface.setCornerRadius(dp(20));
        body.setBackgroundColor(Color.TRANSPARENT);
        dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        dialog.getWindow().getDecorView().setBackground(surface);
        TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
        if (title != null) {
            title.setTextColor(Color.parseColor("#FFE0E0E0"));
            AppFont.applyTo(title);
        }
        dialog.getWindow().setDimAmount(0.38f);
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        dialog.getWindow().setGravity(Gravity.BOTTOM);
        int height = Math.min(dp(720), (int) (getResources().getDisplayMetrics().heightPixels * 0.82f));
        dialog.getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT, height);
    }

    private void showSleepTimerChoices() {
        String[] choices = {
                getString(R.string.sleep_off), getString(R.string.sleep_15_minutes),
                getString(R.string.sleep_30_minutes), getString(R.string.sleep_45_minutes),
                getString(R.string.sleep_60_minutes), getString(R.string.sleep_90_minutes),
                getString(R.string.sleep_custom)
        };
        com.google.android.material.dialog.MaterialAlertDialogBuilder builder = BaseDialog.builder(this)
                .setTitle(R.string.sleep_timer)
                .setItems(choices, (dialog, which) -> {
                    int[] minutes = {0, 15, 30, 45, 60, 90};
                    if (which == 0) setSleepTimer(0);
                    else if (which < minutes.length) setSleepTimer(minutes[which]);
                    else showCustomSleepTimer();
                });
        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        applyChrome(dialog);
        styleDarkChoiceDialog(dialog);
    }

    private void showCustomSleepTimer() {
        com.google.android.material.dialog.MaterialAlertDialogBuilder builder = BaseDialog.builder(this)
                .setTitle(R.string.custom_sleep_timer)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {});
        Context context = builder.getContext();
        TextInputLayout field = MpFields.outlinedText(context, getString(R.string.minutes), null, false);
        TextInputEditText input = field.findViewById(R.id.mp_field_input);
        if (input != null) input.setInputType(InputType.TYPE_CLASS_NUMBER);
        builder.setView(field);
        AlertDialog dialog = builder.create();
        dialog.show();
        applyChrome(dialog);
        styleDarkChoiceDialog(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int minutes;
            try {
                minutes = Integer.parseInt(input == null || input.getText() == null
                        ? "" : input.getText().toString());
            } catch (NumberFormatException e) {
                field.setError(getString(R.string.invalid_number));
                return;
            }
            if (minutes < 1 || minutes > 720) {
                field.setError(getString(R.string.sleep_timer_range));
                return;
            }
            dialog.dismiss();
            setSleepTimer(minutes);
        });
    }

    private void setSleepTimer(int minutes) {
        if (sleepTimerRunnable != null) sleepTimerHandler.removeCallbacks(sleepTimerRunnable);
        sleepTimerRunnable = null;
        sleepTimerDeadline = 0;
        if (minutes > 0) {
            sleepTimerDeadline = android.os.SystemClock.elapsedRealtime() + minutes * 60_000L;
            sleepTimerRunnable = new SleepTimerTask(this);
            sleepTimerHandler.postDelayed(sleepTimerRunnable, minutes * 60_000L);
            MpFeedback.show(this, getString(R.string.sleep_timer_set), null);
        }
    }

    private String sleepTimerLabel() {
        if (sleepTimerDeadline == 0) return getString(R.string.sleep_not_set);
        long remaining = Math.max(0, sleepTimerDeadline - android.os.SystemClock.elapsedRealtime());
        return getString(R.string.sleep_remaining, formatTime((remaining + 999) / 1000 * 1000));
    }

    private String audioTrackLabel() {
        if (playerManager.getSelectedAudioTrack() < 0) return getString(R.string.audio_auto);
        for (PlayerManager.AudioTrack track : playerManager.getAudioTracks()) {
            if (track.playerTrackIndex == playerManager.getSelectedAudioTrack()) return track.label;
        }
        return getString(R.string.audio_auto);
    }

    private void showAudioTrackChoices() {
        List<PlayerManager.AudioTrack> tracks = playerManager.getAudioTracks();
        if (tracks.isEmpty()) {
            MpFeedback.show(this, getString(R.string.no_audio_tracks), null);
            return;
        }
        String[] labels = new String[tracks.size() + 1];
        labels[0] = getString(R.string.audio_auto);
        int checked = playerManager.getSelectedAudioTrack() < 0 ? 0 : -1;
        for (int i = 0; i < tracks.size(); i++) {
            labels[i + 1] = tracks.get(i).label;
            if (tracks.get(i).playerTrackIndex == playerManager.getSelectedAudioTrack()) checked = i + 1;
        }
        com.google.android.material.dialog.MaterialAlertDialogBuilder builder = BaseDialog.builder(this)
                .setTitle(R.string.audio_track)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    int index = which == 0 ? -1 : tracks.get(which - 1).playerTrackIndex;
                    if (!playerManager.selectAudioTrack(index)) {
                        MpFeedback.show(this, getString(R.string.audio_track_change_failed), null);
                    }
                    dialog.dismiss();
                });
        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        applyChrome(dialog);
        styleDarkChoiceDialog(dialog);
    }

    private String subtitleTrackLabel() {
        if (!playerManager.isSubtitlesEnabled() || playerManager.getActiveSubtitleLabel() == null) {
            return getString(R.string.no_subtitles_available);
        }
        return playerManager.getActiveSubtitleLabel();
    }

    private void openSubtitleChoices() {
        if (playerManager.getSubtitleTracks().isEmpty()) {
            MpFeedback.show(this, getString(R.string.no_subtitles_available), null);
            return;
        }
        showSubtitlesDialog();
    }

    private void applyCutoutMode() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return;
        WindowManager.LayoutParams attributes = getWindow().getAttributes();
        attributes.layoutInDisplayCutoutMode = extendIntoCutout
                ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT;
        getWindow().setAttributes(attributes);
    }

    private void showCastDialog() {
        dismissOptions();
        com.google.android.material.dialog.MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context context = builder.getContext();
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(18), dp(20), dp(14));
        GradientDrawable castSurface = new GradientDrawable();
        castSurface.setColor(Color.parseColor("#FF242424"));
        castSurface.setCornerRadius(dp(20));
        content.setBackground(castSurface);
        LinearLayout header = new LinearLayout(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(context);
        title.setText(R.string.cast_to);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        title.setTextColor(Color.parseColor("#FFE0E0E0"));
        AppFont.applyTo(title);
        header.addView(title, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        MaterialButton close = UiButtons.createIcon(context, R.drawable.close_24px,
                getString(R.string.close));
        close.setOnClickListener(v -> {
            if (castDialog != null) castDialog.dismiss();
        });
        header.addView(close);
        content.addView(header);

        TextView hint = new TextView(context);
        hint.setText(R.string.cast_network_hint);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        hint.setTextColor(Color.parseColor("#FF9A9A9A"));
        AppFont.applyTo(hint);
        content.addView(hint);
        ProgressBar progress = new ProgressBar(context);
        progress.setIndeterminate(true);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(
                dp(28), dp(28));
        progressParams.topMargin = dp(14);
        content.addView(progress, progressParams);
        TextView status = new TextView(context);
        status.setText(R.string.cast_searching);
        status.setTextColor(Color.parseColor("#FFE0E0E0"));
        status.setPadding(0, dp(8), 0, dp(8));
        AppFont.applyTo(status);
        content.addView(status);
        LinearLayout results = new LinearLayout(context);
        results.setOrientation(LinearLayout.VERTICAL);
        content.addView(results);
        MaterialButton searchAgain = UiButtons.create(context, R.string.search_again,
                UiButtons.Variant.TEXT);
        searchAgain.setAllCaps(true);
        content.addView(searchAgain);

        castDialog = builder.setView(content).create();
        castDialog.setOnDismissListener(dialog -> {
            if (castDialog != null) {
                castDialog = null;
                cancelCastDiscovery();
            }
        });
        castDialog.show();
        if (castDialog.getWindow() != null) {
            castDialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            castDialog.getWindow().setDimAmount(0.45f);
            castDialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            castDialog.getWindow().setGravity(Gravity.BOTTOM);
            castDialog.getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        searchAgain.setOnClickListener(v -> startCastDiscovery(status, progress, results));
        startCastDiscovery(status, progress, results);
    }

    private void startCastDiscovery(TextView status, ProgressBar progress, LinearLayout results) {
        cancelCastDiscovery();
        int generation = ++castGeneration;
        progress.setVisibility(View.VISIBLE);
        status.setText(R.string.cast_searching);
        results.removeAllViews();
        castTask = AppExecutors.io().submit(() -> {
            List<String> devices = LocalMediaDiscovery.discover(getApplicationContext());
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (generation != castGeneration || castDialog == null || !castDialog.isShowing()) return;
                progress.setVisibility(View.GONE);
                if (devices.isEmpty()) {
                    status.setText(R.string.cast_no_devices);
                    return;
                }
                status.setText(R.string.cast_found_devices);
                for (String device : devices) {
                    TextView item = new TextView(results.getContext());
                    item.setText(device);
                    item.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                    item.setTextColor(Color.parseColor("#FFE0E0E0"));
                    item.setGravity(Gravity.CENTER_VERTICAL);
                    item.setPadding(dp(8), dp(8), dp(8), dp(8));
                    item.setMinHeight(dp(48));
                    AppFont.applyTo(item);
                    results.addView(item);
                }
            });
        });
    }

    private void cancelCastDiscovery() {
        castGeneration++;
        if (castTask != null) {
            castTask.cancel(true);
            castTask = null;
        }
    }

    private void registerPipReceiver() {
        if (pipReceiverRegistered || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        IntentFilter filter = new IntentFilter();
        filter.addAction(PIP_ACTION_PLAY);
        filter.addAction(PIP_ACTION_PREVIOUS);
        filter.addAction(PIP_ACTION_NEXT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(pipActionReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(pipActionReceiver, filter);
        }
        pipReceiverRegistered = true;
    }

    private void unregisterPipReceiver() {
        if (!pipReceiverRegistered) return;
        unregisterReceiver(pipActionReceiver);
        pipReceiverRegistered = false;
    }

    private List<RemoteAction> buildPipActions() {
        List<RemoteAction> actions = new ArrayList<>();
        actions.add(buildPipAction(PIP_ACTION_PREVIOUS, R.drawable.skip_previous_24px,
                getString(R.string.previous), 10));
        int playIcon = playerManager.getState() == PlayerManager.PlayState.PLAYING
                ? R.drawable.pause_24px : R.drawable.ic_start;
        actions.add(buildPipAction(PIP_ACTION_PLAY, playIcon,
                getString(R.string.play_pause), 11));
        actions.add(buildPipAction(PIP_ACTION_NEXT, R.drawable.skip_next_24px,
                getString(R.string.next), 12));
        return actions;
    }

    private RemoteAction buildPipAction(String action, int iconRes, String title, int requestCode) {
        Intent intent = new Intent(action).setPackage(getPackageName());
        PendingIntent pending = PendingIntent.getBroadcast(this, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new RemoteAction(android.graphics.drawable.Icon.createWithResource(this, iconRes),
                title, title, pending);
    }

    private void updatePipActions() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !pipSupported()) return;
        MediaItem item = playerManager.getCurrentItem();
        if (item == null || !item.isVideo) return;
        int[] aspect = PipSupport.aspectRatio(videoW, videoH);
        PictureInPictureParams.Builder builder = new PictureInPictureParams.Builder()
                .setAspectRatio(new Rational(aspect[0], aspect[1]))
                .setActions(buildPipActions());
        try {
            setPictureInPictureParams(builder.build());
        } catch (RuntimeException e) {
            Log.w("MediaPlayerPip", "Cannot update PiP actions", e);
        }
    }

    private void showPlayerSettings() {
        String subState = playerManager.isSubtitlesEnabled()
                && playerManager.getActiveSubtitleLabel() != null
                ? playerManager.getActiveSubtitleLabel() : getString(R.string.subtitles_off_short);
        String[] items = {getString(R.string.keep_screen_on, (playerManager.isKeepScreenOn() ? "ON" : "OFF")),
                getString(R.string.skip_duration_X, (playerManager.getSkipDuration() / 1000)),
                getString(R.string.subtitles_X, subState),
                getString(playerManager.isUsingSoftwareDecoder() ? R.string.codec_use_device : R.string.codec_use_software),
                getString(R.string.close_player)};
        AlertDialog settingsDialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.player_settings)
                .setItems(items, (d, which) -> {
                    switch (which) {
                        case 0:
                            playerManager.setKeepScreenOn(!playerManager.isKeepScreenOn());
                            updateKeepScreenOn();
                            break;
                        case 1:
                            int[] durations = {5000, 10000, 15000, 30000};
                            String[] labels = {"5s", "10s", "15s", "30s"};
                            AlertDialog skipDialog = DialogUtil.showHorizontal(
                                    BaseDialog.builder(this)
                                            .setTitle(R.string.skip_duration)
                                            .setSingleChoiceItems(labels, -1, (d2, w) -> {
                                                if (w >= 0 && w < durations.length) {
                                                    playerManager.setSkipDuration(durations[w]);
                                                    d2.dismiss();
                                                }
                                            }));
                            applyChrome(skipDialog);
                            break;
                        case 2: showSubtitlesDialog(); break;
                        case 3:
                            if (playerManager.isUsingSoftwareDecoder()) playerManager.retryWithDeviceDecoder();
                            else showSoftwareDecoderDialog();
                            break;
                        case 4: finish(); break;
                    }
                }));
        applyChrome(settingsDialog);
    }

    private void offerSoftwareDecoder() {
        MediaItem item = playerManager.getCurrentItem();
        // PlayerManager loads cached codecs automatically, including after a
        // process restart. Only a missing pack needs download consent.
        if (CodecPackManager.isLoaded() || CodecPackManager.isInstalled(this)) return;
        if (!codecBusy && !pipActive && item != null && item != codecPromptedItem
                && playerManager.canRetryWithSoftwareDecoder() && !isFinishing() && !isDestroyed()
                && playerManager.markSoftwareDecoderPrompted(item)) {
            codecPromptedItem = item;
            showSoftwareDecoderDialog();
        }
    }

    private void showSoftwareDecoderDialog() {
        if (codecBusy || playerManager.getCurrentItem() == null) return;
        final MediaItem offered = playerManager.getCurrentItem();
        final boolean available = CodecPackManager.isInstalled(this) || CodecPackManager.isLoaded();
        AlertDialog codecDialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.codec_title)
                .setMessage(available ? R.string.codec_installed_message : R.string.codec_download_message)
                .setNeutralButton(R.string.codec_license, (dialog, which) -> showCodecLicense())
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(available ? R.string.codec_use_software : R.string.download, (dialog, which) -> {
                    if (playerManager.getCurrentItem() == offered) loadSoftwareDecoder(!available);
                }));
        applyChrome(codecDialog);
    }

    private void showCodecLicense() {
        try (java.io.InputStream input = getAssets().open("LGPL-2.1.txt")) {
            java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            String notice = "LibVLC 3.7.8 — VideoLAN and VLC authors\n"
                    + "https://code.videolan.org/videolan/libvlcjni\n"
                    + "https://code.videolan.org/videolan/vlc\n\n"
                    + output.toString("UTF-8");
            AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                    .setTitle(R.string.codec_license).setMessage(notice)
                    .setPositiveButton(android.R.string.ok, null));
            applyChrome(dialog);
            TextView message = dialog.findViewById(android.R.id.message);
            if (message != null) {
                android.text.util.Linkify.addLinks(message, android.text.util.Linkify.WEB_URLS);
                message.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
            }
        } catch (java.io.IOException e) {
            if (e.getMessage() != null) MpFeedback.show(this, e.getMessage(), null);
        }
    }

    private void loadSoftwareDecoder(boolean allowDownload) {
        if (codecBusy) return;
        final MediaItem requested = playerManager.getCurrentItem();
        if (requested == null) return;
        codecBusy = true;
        final int generation = ++codecGeneration;
        ProgressManager pm = new ProgressManager(this, !allowDownload);
        pm.setOperation(R.string.codec_use_software)
                .setText(getString(allowDownload ? R.string.codec_downloading : R.string.codec_loading))
                .setCancellable(true)
                .setHideable(false);
        pm.onCancel(() -> {
            java.util.concurrent.Future<?> task = codecTask;
            if (task != null) task.cancel(true);
            pm.onFinished();
            pm.dismiss();
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (generation == codecGeneration) {
                    codecGeneration++;
                    codecBusy = false;
                    if (codecProgressDialog == pm) codecProgressDialog = null;
                }
            });
        });
        codecProgressDialog = pm;
        pm.show();
        android.content.Context app = getApplicationContext();
        codecTask = AppExecutors.io().submit(() -> {
            String failure = null;
            try {
                CodecPackManager.ensureLoaded(app, allowDownload, (done, total) -> {
                    if (generation == codecGeneration) {
                        pm.setBytes(done, total);
                        if (total > 0) {
                            int percent = (int) (done * 100 / total);
                            pm.setText(percent >= 100
                                    ? getString(R.string.codec_loading)
                                    : getString(R.string.codec_download_progress, percent));
                        }
                    }
                });
            } catch (Exception | LinkageError e) { failure = Exceptions.briefMessage(e); }
            final String error = failure;
            final boolean cancelled = Thread.currentThread().isInterrupted() || pm.isCancelling();
            pm.onFinished();
            pm.dismiss();
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (generation != codecGeneration) return;
                codecBusy = false;
                if (codecProgressDialog == pm) codecProgressDialog = null;
                if (cancelled) return;
                if (error == null) {
                    // A download may outlive a queue change; never restart a different item.
                    if (playerManager.getCurrentItem() == requested
                            && playerManager.getState() != PlayerManager.PlayState.STOPPED) {
                        if (playerManager.isUIVisible() || !requested.isVideo || playerManager.isVideoBackgroundPlay()) {
                            playerManager.retryWithSoftwareDecoder();
                        } else pendingSoftwareItem = requested;
                    }
                } else {
                    AlertDialog failedDialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                            .setTitle(R.string.codec_failed)
                            .setMessage(error)
                            .setNegativeButton(android.R.string.cancel, null)
                            .setPositiveButton(R.string.codec_download_again, (d, w) -> loadSoftwareDecoder(true)));
                    applyChrome(failedDialog);
                }
            });
        });
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        String playPath = intent.getStringExtra("play_path");
        if (playPath != null) {
            playPathWithSiblings(playPath);
        }
    }

    private boolean isCurrentlyLoadedPath(String playPath) {
        if (playPath == null) return false;
        MediaItem current = playerManager.getCurrentItem();
        if (current == null || playerManager.getState() == PlayerManager.PlayState.IDLE) return false;
        if (playPath.equals(current.path)) return true;
        String origin = PrivilegeManager.Staging.originOf(current.path);
        return playPath.equals(origin);
    }

    private void playPathWithSiblings(String playPath) {
        if (playPath == null) return;
        pendingPlayPath = playPath;
        if (siblingScanTask != null) siblingScanTask.cancel(true);
        final int generation = ++siblingScanGeneration;
        if (bufferingIndicator != null) {
            bufferingIndicator.setText(R.string.loading);
            bufferingIndicator.setVisibility(View.VISIBLE);
        }
        siblingScanTask = AppExecutors.io().submit(() -> {
            try {
                File current = new File(playPath);
                boolean stagingCopy = PrivilegeManager.Staging.isStagingFile(this, current);
                if (!stagingCopy && PrivilegeManager.Staging.needsReadableCopy(this, current)
                        && PrivilegeManager.Files.fileOpsOn(this)) {
                    current = PrivilegeManager.Staging.stageForRead(this, playPath);
                    stagingCopy = true;
                }

                List<MediaItem> items = new ArrayList<>();
                int selectedIndex = 0;
                boolean folderScanFailed = false;
                if (!stagingCopy) {
                    File directory = current.getParentFile();
                    File[] siblings = directory != null && directory.isDirectory()
                            ? directory.listFiles() : null;
                    if (siblings == null) {
                        folderScanFailed = true;
                    } else {
                        boolean video = PlayerManager.buildMediaItemFast(current.getAbsolutePath()).isVideo;
                        List<File> media = new ArrayList<>();
                        boolean selectedFound = false;
                        for (File sibling : siblings) {
                            if (sibling == null || !sibling.isFile()) continue;
                            if (Thread.currentThread().isInterrupted()) return;
                            String name = sibling.getName().toLowerCase(Locale.ROOT);
                            int dot = name.lastIndexOf('.');
                            if (dot < 0) continue;
                            String ext = name.substring(dot);
                            boolean siblingVideo = FileUtils.matchExt(ext, FileUtils.VIDEO_EXTS);
                            boolean siblingAudio = FileUtils.matchExt(ext, FileUtils.AUDIO_EXTS);
                            if ((video && siblingVideo) || (!video && siblingAudio)) media.add(sibling);
                        }
                        ListPrefs listPrefs = new ListPrefs(this);
                        File[] sorted = media.toArray(new File[0]);
                        FileSorting.sortFiles(sorted, listPrefs.sortBy(directory.getAbsolutePath()),
                                listPrefs.sortReverse(directory.getAbsolutePath()));
                        for (File sibling : sorted) {
                            String path = sibling.getAbsolutePath();
                            if (path.equals(current.getAbsolutePath())) {
                                selectedIndex = items.size();
                                selectedFound = true;
                                items.add(PlayerManager.buildMediaItem(this, path));
                            } else {
                                items.add(PlayerManager.buildMediaItemFast(path));
                            }
                        }
                        if (!selectedFound) {
                            selectedIndex = items.size();
                            items.add(PlayerManager.buildMediaItem(this, current.getAbsolutePath()));
                        }
                    }
                }
                if (items.isEmpty()) items.add(PlayerManager.buildMediaItem(this, current.getAbsolutePath()));
                boolean reportScanFailure = folderScanFailed;
                int targetIndex = selectedIndex;
                AppExecutors.runOnUiIfAlive(this, () -> {
                    if (generation != siblingScanGeneration || isFinishing() || isDestroyed()) return;
                    if (bufferingIndicator != null) bufferingIndicator.setVisibility(View.GONE);
                    if (reportScanFailure) {
                        MpFeedback.show(this, getString(R.string.video_folder_scan_failed), null);
                    }
                    pendingPlayPath = null;
                    playerManager.play(items, targetIndex);
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(this, () -> {
                    if (generation != siblingScanGeneration || isFinishing() || isDestroyed()) return;
                    if (bufferingIndicator != null) bufferingIndicator.setVisibility(View.GONE);
                    MpFeedback.show(this, Exceptions.briefMessage(e), null);
                    finish();
                });
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        playerManager.incrementUIVisible();
        if (pipActive && !isInPipMode()) {
            // Some devices do not deliver onPictureInPictureModeChanged; the
            // return to full screen can be detected here instead.
            setPipUi(false);
        }
        if (pendingSoftwareItem != null) {
            if (pendingSoftwareItem == playerManager.getCurrentItem()
                    && playerManager.getState() != PlayerManager.PlayState.STOPPED) playerManager.retryWithSoftwareDecoder();
            pendingSoftwareItem = null;
        }
        playerManager.registerCallback(this);
        if (isInPipMode()) registerPipReceiver();
        if (pendingPlayPath != null
                && (siblingScanTask == null || siblingScanTask.isCancelled()
                || siblingScanTask.isDone())) {
            playPathWithSiblings(pendingPlayPath);
        }
        updateUIForCurrentItem();
        updateControlsState();
        updatePlayPauseIcon();
        if (pausedForBackground) {
            playerManager.play();
            pausedForBackground = false;
        }
        startService(new Intent(this, MusicService.class));
        videoContainer.post(this::fitVideo);
        applySystemBars();
        if (playerManager.getState() == PlayerManager.PlayState.ERROR) offerSoftwareDecoder();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (isInPipMode()) registerPipReceiver();
    }

    @Override
    protected void onStop() {
        cancelCastDiscovery();
        if (optionsDialog != null && optionsDialog.isShowing()) optionsDialog.dismiss();
        if (pendingPlayPath != null) {
            siblingScanGeneration++;
            if (siblingScanTask != null) siblingScanTask.cancel(true);
            siblingScanTask = null;
        }
        if (castDialog != null && castDialog.isShowing()) castDialog.dismiss();
        unregisterPipReceiver();
        View content = getWindow().getDecorView().findViewById(android.R.id.content);
        if (content != null) ViewCompat.setOnApplyWindowInsetsListener(content, null);
        super.onStop();
    }

    private void stopPlaybackAndService() {
        try {
            playerManager.clearQueue();
        } catch (Exception ignored) {
        }
        try {
            stopService(new Intent(this, MusicService.class));
        } catch (Exception ignored) {
        }
    }

    @Override
    public void finish() {
        if (!isMinimizing) {
            stopPlaybackAndService();
        }
        super.finish();
    }

    @Override
    protected void onPause() {
        super.onPause();
        playerManager.decrementUIVisible();
        autoHideHandler.removeCallbacks(autoHideRunnable);
        if (isFinishing() && !isMinimizing) {
            stopPlaybackAndService();
        } else if (isChangingConfigurations()) {
            playerManager.markSurfaceChanging();
        } else if (!isInPipMode()
                && playerManager.isPlayingVideo() && !playerManager.isVideoBackgroundPlay()
                && playerManager.getState() == PlayerManager.PlayState.PLAYING) {
            playerManager.pause();
            pausedForBackground = true;
        }
        // Don't (re)start the service here: it is already running whenever
        // something plays, and starting it on every pause kept the app alive
        // in the background after the user left the player.
    }

    @Override
    protected void onDestroy() {
        codecGeneration++;
        siblingScanGeneration++;
        if (siblingScanTask != null) siblingScanTask.cancel(true);
        cancelCastDiscovery();
        unregisterPipReceiver();
        if (codecTask != null) codecTask.cancel(true);
        if (codecProgressDialog != null) codecProgressDialog.dismiss();
        playerManager.unregisterCallback(this);
        playerManager.unregisterSubtitleListener(this);
        if (!isChangingConfigurations()) {
            playerManager.setVideoSizeChangedListener(null);
            playerManager.setSurface(null);
        }
        autoHideHandler.removeCallbacks(autoHideRunnable);
        autoHideHandler.removeCallbacks(autoHideUnlockRunnable);
        if (sleepTimerRunnable != null) sleepTimerHandler.removeCallbacks(sleepTimerRunnable);
        sleepTimerRunnable = null;
        sleepTimerDeadline = 0;
        if (optionsDialog != null) optionsDialog.dismiss();
        if (castDialog != null) castDialog.dismiss();
        View content = getWindow().getDecorView().findViewById(android.R.id.content);
        if (content != null) ViewCompat.setOnApplyWindowInsetsListener(content, null);
        if (isFinishing() && !isMinimizing) {
            try {
                playerManager.clearQueue();
            } catch (Exception ignored) {
            }
            try {
                stopService(new Intent(this, MusicService.class));
            } catch (Exception ignored) {
            }
        }
        super.onDestroy();
    }

    private static String formatTime(long ms) {
        long totalSec = ms / 1000;
        return String.format("%d:%02d", totalSec / 60, totalSec % 60);
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
    }
}

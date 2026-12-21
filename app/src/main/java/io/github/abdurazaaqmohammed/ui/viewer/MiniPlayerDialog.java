package io.github.abdurazaaqmohammed.ui.viewer;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.LinearInterpolator;
import android.widget.ArrayAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.honey.product.R;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

public class MiniPlayerDialog {

    private final Activity activity;
    private final PlayerManager playerManager;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Dialog dialog;
    private Dialog playlistDialog;
    private TextView titleView;
    private TextView artistView;
    private TextView currentTime;
    private TextView totalTime;
    private MaterialButton btnPlayPause;
    private MaterialButton btnRepeat;
    private SeekBar seekBar;
    private FrameLayout artworkDisc;
    private ImageView artworkView;
    private ImageView artworkPlaceholder;
    private ObjectAnimator discAnimator;
    private boolean isShowing;
    private final Runnable progressUpdater = new Runnable() {
        @Override
        public void run() {
            if (!isShowing || dialog == null || !dialog.isShowing()
                    || playerManager.getState() != PlayerManager.PlayState.PLAYING) return;
            updateProgress();
            handler.postDelayed(this, 500);
        }
    };

    private final PlayerManager.PlaybackCallback callback = new PlayerManager.PlaybackCallback() {
        @Override
        public void onStateChanged(PlayerManager.PlayState newState) {
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (!isDialogVisible()) return;
                updatePlayButton(newState);
                updateDiscAnimation(newState);
                handler.removeCallbacks(progressUpdater);
                if (newState == PlayerManager.PlayState.PLAYING) {
                    updateProgress();
                    handler.postDelayed(progressUpdater, 500);
                } else {
                    updateProgress();
                }
            });
        }

        @Override
        public void onProgress(int position, int duration) {}

        @Override
        public void onMediaItemChanged(MediaItem item) {
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (isDialogVisible()) updateTrack(item);
            });
        }

        @Override
        public void onError(String message) {
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (message != null && isDialogVisible()) MpFeedback.show(activity, message, null);
            });
        }

        @Override
        public void onBufferUpdate(int percent) {}
    };

    public MiniPlayerDialog(Activity activity) {
        this.activity = activity;
        this.playerManager = PlayerManager.getInstance(activity);
    }

    public void show() {
        if (isShowing || activity.isFinishing() || activity.isDestroyed()) return;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        View view = BaseDialog.inflate(builder.getContext(), R.layout.dialog_mini_player);
        applyBodyChrome(view);
        bindViews(view);
        createControls(view.getContext(), view.findViewById(R.id.playerControls));
        bindControls(view);

        dialog = builder.setView(view).create();
        dialog.setCanceledOnTouchOutside(true);
        dialog.setOnDismissListener(ignored -> onDismissed());
        dialog.show();
        isShowing = true;
        configureWindow(dialog);
        playerManager.incrementUIVisible();
        playerManager.registerCallback(callback);

        MediaItem current = playerManager.getCurrentItem();
        if (current != null) updateTrack(current);
        PlayerManager.PlayState state = playerManager.getState();
        updatePlayButton(state);
        updateDiscAnimation(state);
        updateRepeatButton();
        updateProgress();
        if (state == PlayerManager.PlayState.PLAYING) {
            handler.postDelayed(progressUpdater, 500);
        }
    }

    public void dismiss() {
        if (dialog != null && dialog.isShowing()) dialog.dismiss();
    }

    public boolean isShowing() {
        return isShowing;
    }

    private void bindViews(View view) {
        titleView = view.findViewById(R.id.trackTitle);
        artistView = view.findViewById(R.id.trackArtist);
        currentTime = view.findViewById(R.id.currentTime);
        totalTime = view.findViewById(R.id.totalTime);
        seekBar = view.findViewById(R.id.seekBar);
        artworkDisc = view.findViewById(R.id.artworkDisc);
        artworkView = view.findViewById(R.id.artworkView);
        artworkPlaceholder = view.findViewById(R.id.artworkPlaceholder);
        titleView.setSelected(true);
        artworkDisc.setLayerType(View.LAYER_TYPE_HARDWARE, null);
    }

    private void bindControls(View root) {
        btnPlayPause.setOnClickListener(view -> playerManager.playPause());
        root.findViewById(R.id.btnPrevious).setOnClickListener(view -> playerManager.previous());
        root.findViewById(R.id.btnNext).setOnClickListener(view -> playerManager.next());
        btnRepeat.setOnClickListener(view -> cyclePlaybackMode());
        root.findViewById(R.id.btnPlaylist).setOnClickListener(view -> showPlaylist());
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (!fromUser) return;
                int duration = playerManager.getDuration();
                if (duration > 0) {
                    playerManager.seekTo((int) ((long) progress * duration / 1000));
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {}

            @Override
            public void onStopTrackingTouch(SeekBar bar) {}
        });
    }

    private void createControls(android.content.Context context, LinearLayout row) {
        btnRepeat = createControl(context, row, R.id.btnRepeat, R.drawable.repeat_24px,
                R.string.music_repeat_list);
        createControl(context, row, R.id.btnPrevious, R.drawable.skip_previous_24px,
                R.string.music_previous);
        btnPlayPause = createControl(context, row, R.id.btnPlayPause, R.drawable.ic_start,
                R.string.music_play);
        createControl(context, row, R.id.btnNext, R.drawable.skip_next_24px,
                R.string.music_next);
        createControl(context, row, R.id.btnPlaylist, R.drawable.queue_music_24px,
                R.string.music_playlist);
    }

    private MaterialButton createControl(android.content.Context context, LinearLayout row,
                                         int id, int icon, int description) {
        MaterialButton button = UiButtons.createIcon(context, icon, description);
        button.setId(id);
        // Keep transport glyphs white against the charcoal player surface.
        button.setIconTint(ColorStateList.valueOf(Color.WHITE));
        button.setIconSize(dp(24));
        button.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
        button.setInsetTop(0);
        button.setInsetBottom(0);
        button.setMinHeight(dp(48));
        button.setMinimumHeight(dp(48));
        button.setMinWidth(dp(48));
        button.setMinimumWidth(dp(48));
        button.setLayoutParams(new LinearLayout.LayoutParams(0, dp(48), 1f));
        AppFont.applyTo(button);
        row.addView(button);
        return button;
    }

    private void updateTrack(MediaItem item) {
        if (item == null) return;
        titleView.setText(trackTitle(item));
        artistView.setText(nonBlank(item.artist)
                ? item.artist : activity.getString(R.string.music_unknown_artist));
        resetDisc();
        requestArtwork(item);
    }

    private void requestArtwork(MediaItem item) {
        artworkView.setTag(null);
        artworkView.setImageDrawable(null);
        artworkView.setVisibility(View.GONE);
        artworkPlaceholder.setVisibility(View.VISIBLE);
        if (item.path == null) return;

        long modified = new File(item.path).lastModified();
        int size = Math.max(96, Math.min(768, Math.round(200 * activity.getResources()
                .getDisplayMetrics().density)));
        String key = AudioArtworkLoader.cacheKey(item.path, modified) + '#' + size;
        artworkView.setTag(key);
        AudioArtworkLoader.loadPlayerArtwork(item.path, modified, size, result -> {
            if (!isDialogVisible() || !key.equals(artworkView.getTag())) return;
            if (nonBlank(result.title)) titleView.setText(result.title);
            if (nonBlank(result.artist)) artistView.setText(result.artist);
            if (result.bitmap != null) {
                artworkView.setImageBitmap(result.bitmap);
                artworkView.setVisibility(View.VISIBLE);
                artworkPlaceholder.setVisibility(View.GONE);
            }
        });
    }

    private void resetDisc() {
        if (discAnimator != null) {
            discAnimator.cancel();
            discAnimator = null;
        }
        artworkDisc.setRotation(0f);
        updateDiscAnimation(playerManager.getState());
    }

    private void updateDiscAnimation(PlayerManager.PlayState state) {
        if (!isDialogVisible()) return;
        if (state == PlayerManager.PlayState.PLAYING) {
            if (discAnimator == null) {
                discAnimator = ObjectAnimator.ofFloat(artworkDisc, View.ROTATION, 0f, 360f);
                discAnimator.setDuration(19_000);
                discAnimator.setRepeatCount(ValueAnimator.INFINITE);
                discAnimator.setInterpolator(new LinearInterpolator());
            }
            if (discAnimator.isPaused()) discAnimator.resume();
            else if (!discAnimator.isStarted()) discAnimator.start();
        } else if (discAnimator != null && discAnimator.isStarted() && !discAnimator.isPaused()) {
            discAnimator.pause();
        }
    }

    private void updatePlayButton(PlayerManager.PlayState state) {
        boolean playing = state == PlayerManager.PlayState.PLAYING;
        btnPlayPause.setIconResource(playing ? R.drawable.pause_24px : R.drawable.ic_start);
        btnPlayPause.setContentDescription(activity.getString(
                playing ? R.string.music_pause : R.string.music_play));
    }

    private void updateProgress() {
        if (seekBar == null) return;
        int position = playerManager.getCurrentPosition();
        int duration = playerManager.getDuration();
        seekBar.setProgress(duration > 0 ? (int) ((long) position * 1000 / duration) : 0);
        currentTime.setText(formatTime(position));
        totalTime.setText(formatTime(duration));
    }

    private void cyclePlaybackMode() {
        if (playerManager.isShuffle()) {
            playerManager.setShuffle(false);
            playerManager.setRepeatMode(PlayerManager.RepeatMode.ALL);
        } else if (playerManager.getRepeatMode() == PlayerManager.RepeatMode.ALL) {
            playerManager.setRepeatMode(PlayerManager.RepeatMode.ONE);
        } else if (playerManager.getRepeatMode() == PlayerManager.RepeatMode.ONE) {
            playerManager.setRepeatMode(PlayerManager.RepeatMode.OFF);
            playerManager.setShuffle(true);
        } else {
            playerManager.setRepeatMode(PlayerManager.RepeatMode.ALL);
        }
        updateRepeatButton();
    }

    private void updateRepeatButton() {
        if (playerManager.isShuffle()) {
            btnRepeat.setIconResource(R.drawable.shuffle_24px);
            btnRepeat.setContentDescription(activity.getString(R.string.music_shuffle));
        } else if (playerManager.getRepeatMode() == PlayerManager.RepeatMode.ONE) {
            btnRepeat.setIconResource(R.drawable.repeat_one_24px);
            btnRepeat.setContentDescription(activity.getString(R.string.music_repeat_one));
        } else if (playerManager.getRepeatMode() == PlayerManager.RepeatMode.ALL) {
            btnRepeat.setIconResource(R.drawable.repeat_on_24px);
            btnRepeat.setContentDescription(activity.getString(R.string.music_repeat_list));
        } else {
            btnRepeat.setIconResource(R.drawable.repeat_24px);
            btnRepeat.setContentDescription(activity.getString(R.string.music_repeat_list));
        }
    }

    private void showPlaylist() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        android.content.Context dialogContext = builder.getContext();
        LinearLayout content = new LinearLayout(dialogContext);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setBackgroundResource(R.drawable.bg_music_player_dialog);
        TextView heading = new TextView(dialogContext);
        heading.setText(R.string.music_playlist);
        heading.setTextColor(activity.getColor(R.color.music_player_title));
        heading.setTextSize(18);
        heading.setPadding(dp(20), dp(18), dp(20), dp(12));
        AppFont.applyTo(heading);
        content.addView(heading, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        List<Integer> queueIndices = new ArrayList<>();
        List<String> titles = new ArrayList<>();
        List<MediaItem> queue = playerManager.getQueue();
        for (int i = 0; i < queue.size(); i++) {
            MediaItem item = queue.get(i);
            if (item == null || item.isVideo) continue;
            queueIndices.add(i);
            titles.add(nonBlank(item.title) ? item.title
                    : item.path == null ? activity.getString(R.string.media_unknown)
                    : new File(item.path).getName());
        }

        ListView list = new ListView(dialogContext);
        list.setDivider(new ColorDrawable(activity.getColor(R.color.mp_dark_divider)));
        list.setDividerHeight(dp(1));
        list.setBackgroundColor(activity.getColor(R.color.music_player_surface));
        list.setAdapter(new ArrayAdapter<String>(dialogContext,
                android.R.layout.simple_list_item_1, titles) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView row = convertView instanceof TextView
                        ? (TextView) convertView : new TextView(dialogContext);
                row.setText(getItem(position));
                row.setTextColor(activity.getColor(R.color.music_player_title));
                row.setTextSize(15);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(20), dp(12), dp(20), dp(12));
                row.setMinHeight(dp(48));
                AppFont.applyTo(row);
                return row;
            }
        });
        list.setOnItemClickListener((parent, row, position, id) -> {
            if (position < queueIndices.size()) playerManager.addAndPlay(queueIndices.get(position));
            if (playlistDialog != null) playlistDialog.dismiss();
        });
        int listHeight = Math.min(dp(380),
                Math.round(activity.getResources().getDisplayMetrics().heightPixels * 0.55f));
        content.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(dp(120), listHeight)));

        playlistDialog = builder.setView(content).create();
        playlistDialog.setCanceledOnTouchOutside(true);
        playlistDialog.show();
        configureWindow(playlistDialog);
        if (playlistDialog instanceof AlertDialog alertDialog) {
            DialogUtil.applyAppFont(alertDialog);
        }
    }

    private void onDismissed() {
        isShowing = false;
        handler.removeCallbacks(progressUpdater);
        playerManager.unregisterCallback(callback);
        playerManager.decrementUIVisible();
        playerManager.clearQueue();
        if (playlistDialog != null && playlistDialog.isShowing()) playlistDialog.dismiss();
        if (discAnimator != null) {
            discAnimator.cancel();
            discAnimator = null;
        }
        if (artworkDisc != null) {
            artworkDisc.setLayerType(View.LAYER_TYPE_NONE, null);
        }
        dialog = null;
        playlistDialog = null;
    }

    private boolean isDialogVisible() {
        return isShowing && dialog != null && dialog.isShowing();
    }

    private void configureWindow(Dialog target) {
        Window window = target.getWindow();
        if (window == null) return;
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        WindowManager.LayoutParams params = window.getAttributes();
        params.width = Math.max(dp(240),
                Math.min(activity.getResources().getDisplayMetrics().widthPixels - dp(32), dp(420)));
        params.height = WindowManager.LayoutParams.WRAP_CONTENT;
        params.gravity = Gravity.CENTER;
        params.dimAmount = 0.62f;
        window.setAttributes(params);
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
    }

    private static String formatTime(long ms) {
        long totalSec = Math.max(0, ms) / 1000;
        return String.format(Locale.getDefault(), "%d:%02d", totalSec / 60, totalSec % 60);
    }

    private static boolean nonBlank(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private String trackTitle(MediaItem item) {
        if (nonBlank(item.title)) return item.title;
        if (item.path != null) {
            String name = new File(item.path).getName();
            if (nonBlank(name)) return name;
        }
        return activity.getString(R.string.media_unknown);
    }

    private int dp(float value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private static void applyBodyChrome(View root) {
        if (root instanceof TextView text) AppFont.applyTo(text);
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                applyBodyChrome(group.getChildAt(i));
            }
        }
    }
}

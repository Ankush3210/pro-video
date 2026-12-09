package com.ankush.swipevault.ui.main;

import android.Manifest;
import android.app.PictureInPictureParams;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.util.Rational;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.OptIn;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.media3.common.Format;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.ankush.swipevault.R;
import com.ankush.swipevault.data.FolderItem;
import com.ankush.swipevault.data.VaultDatabaseHelper;
import com.ankush.swipevault.data.VideoItem;
import com.ankush.swipevault.engine.MediaStoreScanner;
import com.ankush.swipevault.theme.AppConfig;
import com.ankush.swipevault.ui.feed.ReelsAdapter;
import com.ankush.swipevault.ui.organizer.FileTransferManager;
import com.ankush.swipevault.ui.organizer.FolderPickerSheet;
import com.ankush.swipevault.ui.settings.HudCustomizerSheet;
import com.ankush.swipevault.ui.settings.ThemeStudioSheet;

import java.io.File;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    private AppConfig config;
    private VaultDatabaseHelper dbHelper;
    private FileTransferManager transferManager;

    private FrameLayout rootContainer;
    private ImageView ivCustomWallpaper;
    private View wallpaperDimLayer;
    private ViewPager2 viewPagerReels;
    private LinearLayout topHudBar, loadingOverlay, emptyView, audioModeBanner;
    private ImageButton btnRestoreHud;
    private TextView tvFolderFilterLabel, tvCounter, tvLoadingText;

    private final List<VideoItem> allVideos = new ArrayList<>();
    private final List<VideoItem> displayedVideos = new ArrayList<>();
    private final List<FolderItem> detectedFolders = new ArrayList<>();
    private ReelsAdapter adapter;
    private String selectedFolderFilter = "ALL";
    private boolean isAudioOnlyMode = false;
    private CountDownTimer sleepTimer;

    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private final Runnable ecoHudDimRunnable = () -> {
        if (config != null && config.isAutoDimHud()) {
            topHudBar.animate().alpha(0.28f).setDuration(250).start();
            if (adapter != null) adapter.setHudDimmed(true);
        }
    };

    private final ActivityResultLauncher<String> readPermLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) checkFullStorageAndLoad();
            });

    private final ActivityResultLauncher<String> wallpaperPickerLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    try {
                        getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    } catch (Exception ignored) {}
                    config.setWallpaperUri(uri.toString());
                    applyThemeAndWallpaper();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(R.layout.activity_main);

        config = new AppConfig(this);
        dbHelper = new VaultDatabaseHelper(this);
        transferManager = new FileTransferManager(this, ioExecutor, dbHelper);

        rootContainer = findViewById(R.id.rootContainer);
        ivCustomWallpaper = findViewById(R.id.ivCustomWallpaper);
        wallpaperDimLayer = findViewById(R.id.wallpaperDimLayer);
        viewPagerReels = findViewById(R.id.viewPagerReels);
        topHudBar = findViewById(R.id.topHudBar);
        loadingOverlay = findViewById(R.id.loadingOverlay);
        emptyView = findViewById(R.id.emptyView);
        audioModeBanner = findViewById(R.id.audioModeBanner);
        btnRestoreHud = findViewById(R.id.btnRestoreHud);
        tvFolderFilterLabel = findViewById(R.id.tvFolderFilterLabel);
        tvCounter = findViewById(R.id.tvCounter);
        tvLoadingText = findViewById(R.id.tvLoadingText);

        applyThemeAndWallpaper();
        applyTopHudVisibility();

        findViewById(R.id.btnGrantPerm).setOnClickListener(v -> requestStoragePermissions());
        findViewById(R.id.btnFilterFolder).setOnClickListener(v -> openFolderFilterSheet());

        findViewById(R.id.btnShuffleToggle).setOnClickListener(v -> {
            wakeEcoHud();
            Collections.shuffle(displayedVideos);
            adapter.notifyDataSetChanged();
            if (!displayedVideos.isEmpty()) {
                viewPagerReels.setCurrentItem(0, false);
                activatePage(0);
            }
            Toast.makeText(this, "Shuffled feed", Toast.LENGTH_SHORT).show();
        });

        findViewById(R.id.btnThemes).setOnClickListener(v -> {
            wakeEcoHud();
            ThemeStudioSheet.show(this, config, new ThemeStudioSheet.ThemeChangedCallback() {
                @Override
                public void onThemeUpdated() {
                    applyThemeAndWallpaper();
                }

                @Override
                public void onRequestWallpaperPick() {
                    wallpaperPickerLauncher.launch("image/*");
                }
            });
        });

        findViewById(R.id.btnCleanScreen).setOnClickListener(v -> {
            topHudBar.setVisibility(View.GONE);
            btnRestoreHud.setVisibility(View.VISIBLE);
            adapter.setCleanScreenMode(true);
            Toast.makeText(this, "Clean Screen ON", Toast.LENGTH_SHORT).show();
        });

        btnRestoreHud.setOnClickListener(v -> {
            btnRestoreHud.setVisibility(View.GONE);
            topHudBar.setVisibility(View.VISIBLE);
            adapter.setCleanScreenMode(false);
            wakeEcoHud();
        });

        findViewById(R.id.btnSettings).setOnClickListener(v -> {
            wakeEcoHud();
            HudCustomizerSheet.show(this, config, new HudCustomizerSheet.SettingsChangedCallback() {
                @Override
                public void onHudToggled() {
                    applyTopHudVisibility();
                    adapter.refreshHudVisibility();
                }

                @Override
                public void onSortChanged() {
                    scanAllVideosFast();
                }
            });
        });

        adapter = new ReelsAdapter(this, displayedVideos, config, dbHelper, new ReelsAdapter.ReelCallback() {
            @Override
            public void onOneClickMoveDialog(VideoItem video, int pos) {
                openMoveToFolderSheet(video, pos, true);
            }

            @Override
            public void onQuickPinMove(VideoItem video, int pos, File destFolder) {
                executeMoveOrCopy(video, pos, destFolder, true);
            }

            @Override
            public void onOneClickDelete(VideoItem video, int pos) {
                transferManager.oneClickDeleteWithUndo(viewPagerReels, video, pos, new FileTransferManager.TransferResult() {
                    @Override public void onMoveSuccess(File destFile, String oldFolderPath) {}
                    @Override public void onCopySuccess(String destFolderName) {}

                    @Override
                    public void onOneClickDeleted(VideoItem delVideo, int removedPos, File stagedTrashFile) {
                        allVideos.remove(delVideo);
                        updateFolderCounts(delVideo.folderPath, null, null);
                        removeItemAt(removedPos);
                    }

                    @Override
                    public void onRestored(VideoItem restoredVideo, int restorePos) {
                        allVideos.add(0, restoredVideo);
                        updateFolderCounts(null, restoredVideo.folderPath, restoredVideo.folderName);
                        int insertIdx = Math.min(restorePos, displayedVideos.size());
                        displayedVideos.add(insertIdx, restoredVideo);
                        adapter.notifyItemInserted(insertIdx);
                        viewPagerReels.setCurrentItem(insertIdx, false);
                        activatePage(insertIdx);
                        Toast.makeText(MainActivity.this, "Restored", Toast.LENGTH_SHORT).show();
                    }
                });
            }

            @Override
            public void onToggleFavorite(VideoItem video, int pos) {
                boolean nowFav = dbHelper.toggleFavorite(video.filePath);
                adapter.notifyItemChanged(pos);
                Toast.makeText(MainActivity.this, nowFav ? "Added to Favorites" : "Removed from Favorites", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onVideoFinishedAutoAdvance(int pos) {
                if (pos + 1 < displayedVideos.size()) {
                    viewPagerReels.setCurrentItem(pos + 1, true);
                }
            }

            @Override
            public void onOpenMoreTools(VideoItem video, int pos, ExoPlayer player, Bitmap currentFrame) {
                openMoreToolsDialog(video, pos, player, currentFrame);
            }

            @Override
            public void onUserInteractionWakeHud() {
                wakeEcoHud();
            }
        });

        viewPagerReels.setAdapter(adapter);
        viewPagerReels.setOffscreenPageLimit(1);
        viewPagerReels.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                activatePage(position);
                wakeEcoHud();
            }
        });

        requestStoragePermissions();
    }

    private void wakeEcoHud() {
        mainHandler.removeCallbacks(ecoHudDimRunnable);
        topHudBar.animate().alpha(1.0f).setDuration(150).start();
        if (adapter != null) adapter.setHudDimmed(false);
        if (config.isAutoDimHud()) {
            mainHandler.postDelayed(ecoHudDimRunnable, 3500);
        }
    }

    private void activatePage(int pos) {
        RecyclerView rv = (RecyclerView) viewPagerReels.getChildAt(0);
        if (rv != null) adapter.setActivePosition(pos, rv);
        updateCounter(pos);
    }

    private void applyThemeAndWallpaper() {
        int bgColor = config.resolveBgColor();
        rootContainer.setBackgroundColor(bgColor);

        String wpUri = config.getWallpaperUri();
        if (wpUri != null && !wpUri.isEmpty()) {
            try {
                ivCustomWallpaper.setImageURI(Uri.parse(wpUri));
                ivCustomWallpaper.setVisibility(View.VISIBLE);
                int alpha = (int) ((config.getWallpaperDim() / 100.0) * 255);
                wallpaperDimLayer.setBackgroundColor(Color.argb(alpha, Color.red(bgColor), Color.green(bgColor), Color.blue(bgColor)));
                wallpaperDimLayer.setVisibility(View.VISIBLE);
            } catch (Exception e) {
                ivCustomWallpaper.setVisibility(View.GONE);
                wallpaperDimLayer.setVisibility(View.GONE);
            }
        } else {
            ivCustomWallpaper.setVisibility(View.GONE);
            wallpaperDimLayer.setVisibility(View.GONE);
        }
    }

    private void applyTopHudVisibility() {
        findViewById(R.id.btnFilterFolder).setVisibility(config.isFeatureEnabled("top_folder", true) ? View.VISIBLE : View.GONE);
        tvCounter.setVisibility(config.isFeatureEnabled("top_counter", true) ? View.VISIBLE : View.GONE);
    }

    private void requestStoragePermissions() {
        String readPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                ? Manifest.permission.READ_MEDIA_VIDEO
                : Manifest.permission.READ_EXTERNAL_STORAGE;

        if (ContextCompat.checkSelfPermission(this, readPerm) != PackageManager.PERMISSION_GRANTED) {
            emptyView.setVisibility(View.VISIBLE);
            readPermLauncher.launch(readPerm);
        } else {
            checkFullStorageAndLoad();
        }
    }

    private void checkFullStorageAndLoad() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            new AlertDialog.Builder(this)
                    .setTitle("Enable 1-Click Delete & 1-Click Move")
                    .setMessage("Grant 'All files access' so SwipeVault Pro can move and delete downloaded reels in 1 click without Android confirmation dialogs.")
                    .setPositiveButton("Allow", (d, w) -> {
                        try {
                            Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                            i.setData(Uri.parse("package:" + getPackageName()));
                            startActivity(i);
                        } catch (Exception e) {
                            startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                        }
                    })
                    .setNegativeButton("Continue", (d, w) -> scanAllVideosFast())
                    .show();
        } else {
            scanAllVideosFast();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (allVideos.isEmpty()) {
            String readPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    ? Manifest.permission.READ_MEDIA_VIDEO
                    : Manifest.permission.READ_EXTERNAL_STORAGE;
            if (ContextCompat.checkSelfPermission(this, readPerm) == PackageManager.PERMISSION_GRANTED) {
                scanAllVideosFast();
            }
        } else {
            adapter.resumeCurrent();
        }
    }

    @Override
    protected void onPause() {
        boolean inPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode();
        if (!isAudioOnlyMode && !inPip) {
            adapter.pauseCurrent();
        }
        super.onPause();
    }

    @Override
    public void onPictureInPictureModeChanged(boolean isInPictureInPictureMode, Configuration newConfig) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig);
        if (isInPictureInPictureMode) {
            topHudBar.setVisibility(View.GONE);
            btnRestoreHud.setVisibility(View.GONE);
            adapter.setCleanScreenMode(true);
        } else {
            topHudBar.setVisibility(View.VISIBLE);
            adapter.setCleanScreenMode(false);
        }
    }

    private void scanAllVideosFast() {
        emptyView.setVisibility(View.GONE);
        loadingOverlay.setVisibility(View.VISIBLE);
        tvLoadingText.setText("Indexing video folders...");

        ioExecutor.execute(() -> {
            MediaStoreScanner.ScanResult res = MediaStoreScanner.scanAll(getContentResolver(), config.getSortMode());
            mainHandler.post(() -> {
                allVideos.clear();
                allVideos.addAll(res.videos);
                detectedFolders.clear();
                detectedFolders.addAll(res.folders);
                loadingOverlay.setVisibility(View.GONE);
                applyFolderFilter(selectedFolderFilter);
                wakeEcoHud();
            });
        });
    }

    private void applyFolderFilter(String folderPath) {
        selectedFolderFilter = folderPath;
        displayedVideos.clear();

        if ("ALL".equals(folderPath)) {
            displayedVideos.addAll(allVideos);
            tvFolderFilterLabel.setText("All (" + allVideos.size() + ")");
        } else if ("FAVORITES".equals(folderPath)) {
            Set<String> favs = dbHelper.getFavoritePaths();
            for (VideoItem v : allVideos) {
                if (favs.contains(v.filePath)) displayedVideos.add(v);
            }
            tvFolderFilterLabel.setText("Favorites (" + displayedVideos.size() + ")");
        } else {
            String label = "Folder";
            for (VideoItem v : allVideos) {
                if (v.folderPath.equals(folderPath)) {
                    displayedVideos.add(v);
                    label = v.folderName;
                }
            }
            tvFolderFilterLabel.setText(label + " (" + displayedVideos.size() + ")");
        }

        adapter.notifyDataSetChanged();
        if (!displayedVideos.isEmpty()) {
            viewPagerReels.setCurrentItem(0, false);
            viewPagerReels.post(() -> activatePage(0));
        } else {
            tvCounter.setText("0 / 0");
        }
    }

    private void updateCounter(int pos) {
        if (displayedVideos.isEmpty()) tvCounter.setText("0 / 0");
        else tvCounter.setText((pos + 1) + " / " + displayedVideos.size());
    }

    private void openFolderFilterSheet() {
        List<FolderItem> choices = new ArrayList<>();
        choices.add(new FolderItem("All Video Folders", "ALL", allVideos.size()));
        choices.add(new FolderItem("Starred Favorites", "FAVORITES", dbHelper.getFavoritePaths().size()));
        choices.addAll(detectedFolders);

        FolderPickerSheet.show(this, "Filter By Video Folder", false, choices, config, dbHelper,
                new FolderPickerSheet.FolderSelectListener() {
                    @Override
                    public void onFolderChosen(FolderItem folder) {
                        applyFolderFilter(folder.path);
                    }

                    @Override
                    public void onPinsUpdated() {
                        adapter.refreshHudVisibility();
                    }
                });
    }

    private void openMoveToFolderSheet(VideoItem video, int pos, boolean isMove) {
        List<FolderItem> targets = new ArrayList<>();
        for (FolderItem f : detectedFolders) {
            if (!isMove || !f.path.equals(video.folderPath)) {
                targets.add(f);
            }
        }

        FolderPickerSheet.show(this, isMove ? "Move Video To Folder" : "Copy Video To Folder", isMove, targets, config, dbHelper,
                new FolderPickerSheet.FolderSelectListener() {
                    @Override
                    public void onFolderChosen(FolderItem folder) {
                        executeMoveOrCopy(video, pos, new File(folder.path), isMove);
                    }

                    @Override
                    public void onPinsUpdated() {
                        adapter.refreshHudVisibility();
                    }
                });
    }

    private void executeMoveOrCopy(VideoItem video, int pos, File destDir, boolean isMove) {
        transferManager.moveOrCopyVideo(video, destDir, isMove, new FileTransferManager.TransferResult() {
            @Override
            public void onMoveSuccess(File destFile, String oldFolderPath) {
                updateFolderCounts(oldFolderPath, destDir.getAbsolutePath(), destDir.getName());
                Toast.makeText(MainActivity.this, "Moved -> " + destDir.getName(), Toast.LENGTH_SHORT).show();
                if (!"ALL".equals(selectedFolderFilter) && pos >= 0) {
                    removeItemAt(pos);
                } else if (pos >= 0) {
                    adapter.notifyItemChanged(pos);
                }
            }

            @Override
            public void onCopySuccess(String destFolderName) {
                updateFolderCounts(null, destDir.getAbsolutePath(), destFolderName);
                Toast.makeText(MainActivity.this, "Copied -> " + destFolderName, Toast.LENGTH_SHORT).show();
            }

            @Override public void onOneClickDeleted(VideoItem video, int removedPos, File stagedTrashFile) {}
            @Override public void onRestored(VideoItem video, int restorePos) {}
        });
    }

    private void removeItemAt(int position) {
        if (position < 0 || position >= displayedVideos.size()) return;
        displayedVideos.remove(position);
        adapter.notifyItemRemoved(position);
        updateCounter(Math.min(position, displayedVideos.size() - 1));
        viewPagerReels.post(() -> {
            int next = viewPagerReels.getCurrentItem();
            if (!displayedVideos.isEmpty()) activatePage(next);
        });
    }

    private void updateFolderCounts(String oldPath, String newPath, String newName) {
        if (oldPath != null) {
            for (int i = 0; i < detectedFolders.size(); i++) {
                FolderItem f = detectedFolders.get(i);
                if (f.path.equals(oldPath)) {
                    f.count--;
                    if (f.count <= 0) detectedFolders.remove(i);
                    break;
                }
            }
        }
        if (newPath != null) {
            boolean found = false;
            for (FolderItem f : detectedFolders) {
                if (f.path.equals(newPath)) {
                    f.count++;
                    found = true;
                    break;
                }
            }
            if (!found) detectedFolders.add(0, new FolderItem(newName, newPath, 1));
        }
    }

    private void openMoreToolsDialog(VideoItem video, int pos, ExoPlayer player, Bitmap frame) {
        String[] tools = {
                "Copy Video to Another Folder",
                "Rename Video File",
                "Capture Frame Screenshot",
                isAudioOnlyMode ? "Switch Back to Video Mode" : "Play as Audio (Eco Screen Dim)",
                "Picture-in-Picture (PiP)",
                "Sleep Timer",
                "4K / HEVC Codec Properties",
                "Share Video"
        };

        new AlertDialog.Builder(this)
                .setTitle("Pro Video Tools")
                .setItems(tools, (d, which) -> {
                    if (which == 0) openMoveToFolderSheet(video, pos, false);
                    else if (which == 1) openRenameDialog(video, pos);
                    else if (which == 2) saveFramePng(frame);
                    else if (which == 3) {
                        isAudioOnlyMode = !isAudioOnlyMode;
                        audioModeBanner.setVisibility(isAudioOnlyMode ? View.VISIBLE : View.GONE);
                        viewPagerReels.setAlpha(isAudioOnlyMode ? 0.04f : 1.0f);
                    } else if (which == 4) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            enterPictureInPictureMode(new PictureInPictureParams.Builder().setAspectRatio(new Rational(9, 16)).build());
                        }
                    } else if (which == 5) openSleepTimerDialog();
                    else if (which == 6) showMediaInfoDialog(video, player);
                    else if (which == 7) {
                        Intent share = new Intent(Intent.ACTION_SEND);
                        share.setType("video/*");
                        share.putExtra(Intent.EXTRA_STREAM, video.uri);
                        share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        startActivity(Intent.createChooser(share, "Share Video"));
                    }
                })
                .show();
    }

    private void openRenameDialog(VideoItem video, int pos) {
        EditText input = new EditText(this);
        input.setText(video.name);
        new AlertDialog.Builder(this)
                .setTitle("Rename Video")
                .setView(input)
                .setPositiveButton("Rename", (d, w) -> {
                    String newName = input.getText().toString().trim();
                    if (newName.isEmpty() || newName.equals(video.name)) return;
                    File src = new File(video.filePath);
                    File dst = new File(src.getParentFile(), newName);
                    if (src.renameTo(dst)) {
                        video.name = newName;
                        video.filePath = dst.getAbsolutePath();
                        MediaScannerConnection.scanFile(this, new String[]{dst.getAbsolutePath()}, new String[]{"video/*"}, null);
                        adapter.notifyItemChanged(pos);
                        Toast.makeText(this, "Renamed", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this, "Rename failed", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void saveFramePng(Bitmap frame) {
        if (frame == null) {
            Toast.makeText(this, "Frame unavailable while paused", Toast.LENGTH_SHORT).show();
            return;
        }
        ioExecutor.execute(() -> {
            String name = "SwipeVault_Frame_" + System.currentTimeMillis() + ".png";
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Images.Media.DISPLAY_NAME, name);
            cv.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cv.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/SwipeVault");
            }
            Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
            boolean saved = false;
            if (uri != null) {
                try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                    saved = frame.compress(Bitmap.CompressFormat.PNG, 100, os);
                } catch (Exception ignored) {}
            }
            boolean ok = saved;
            mainHandler.post(() -> Toast.makeText(this, ok ? "Saved to Pictures/SwipeVault" : "Save failed", Toast.LENGTH_SHORT).show());
        });
    }

    private void openSleepTimerDialog() {
        String[] opts = {"Off", "15 Minutes", "30 Minutes", "45 Minutes", "60 Minutes"};
        int[] mins = {0, 15, 30, 45, 60};
        new AlertDialog.Builder(this)
                .setTitle("Eco Sleep Timer")
                .setItems(opts, (d, which) -> {
                    if (sleepTimer != null) sleepTimer.cancel();
                    if (mins[which] == 0) {
                        Toast.makeText(this, "Sleep timer off", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    sleepTimer = new CountDownTimer(mins[which] * 60_000L, 60_000L) {
                        @Override public void onTick(long millisUntilFinished) {}
                        @Override
                        public void onFinish() {
                            adapter.pauseCurrent();
                            Toast.makeText(MainActivity.this, "Sleep timer paused video", Toast.LENGTH_LONG).show();
                        }
                    }.start();
                    Toast.makeText(this, "Timer set: " + mins[which] + " min", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    @OptIn(markerClass = UnstableApi.class)
    private void showMediaInfoDialog(VideoItem video, ExoPlayer player) {
        StringBuilder sb = new StringBuilder();
        sb.append("File: ").append(video.name).append("\n");
        sb.append("Folder: ").append(video.folderName).append("\n");
        sb.append("Path: ").append(video.filePath).append("\n");
        sb.append("Size: ").append(String.format(Locale.US, "%.2f MB", video.sizeBytes / (1024.0 * 1024.0))).append("\n");
        if (player != null && player.getVideoFormat() != null) {
            Format vf = player.getVideoFormat();
            sb.append("Resolution: ").append(vf.width).append(" x ").append(vf.height).append("\n");
            sb.append("Codec: ").append(vf.sampleMimeType).append("\n");
            if (vf.frameRate > 0) sb.append("FPS: ").append(vf.frameRate).append("\n");
        }
        new AlertDialog.Builder(this)
                .setTitle("Video Properties")
                .setMessage(sb.toString())
                .setPositiveButton("OK", null)
                .show();
    }

    @Override
    protected void onDestroy() {
        mainHandler.removeCallbacks(ecoHudDimRunnable);
        if (sleepTimer != null) sleepTimer.cancel();
        if (adapter != null) adapter.pauseCurrent();
        ioExecutor.shutdownNow();
        super.onDestroy();
    }
}

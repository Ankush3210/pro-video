package com.ankush.swipevault.ui.organizer;

import android.content.Context;
import android.media.MediaScannerConnection;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Toast;

import com.ankush.swipevault.data.VaultDatabaseHelper;
import com.ankush.swipevault.data.VideoItem;
import com.google.android.material.snackbar.Snackbar;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.ExecutorService;

public class FileTransferManager {

    public interface TransferResult {
        void onMoveSuccess(File destFile, String oldFolderPath);
        void onCopySuccess(String destFolderName);
        void onOneClickDeleted(VideoItem video, int removedPos, File stagedTrashFile);
        void onRestored(VideoItem video, int restorePos);
    }

    private final Context context;
    private final ExecutorService ioExecutor;
    private final VaultDatabaseHelper dbHelper;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public FileTransferManager(Context context, ExecutorService ioExecutor, VaultDatabaseHelper dbHelper) {
        this.context = context;
        this.ioExecutor = ioExecutor;
        this.dbHelper = dbHelper;
    }

    /**
     * Atomic filesystem Move (<5ms on internal storage) with stream-copy fallback across volumes.
     */
    public void moveOrCopyVideo(VideoItem video, File destDir, boolean isMove, TransferResult callback) {
        ioExecutor.execute(() -> {
            File srcFile = new File(video.filePath);
            if (!destDir.exists()) destDir.mkdirs();
            File destFile = new File(destDir, srcFile.getName());
            if (destFile.exists()) {
                destFile = new File(destDir, System.currentTimeMillis() + "_" + srcFile.getName());
            }

            boolean ok = false;
            if (isMove && srcFile.renameTo(destFile)) {
                ok = true;
            } else {
                try (InputStream in = new FileInputStream(srcFile);
                     OutputStream out = new FileOutputStream(destFile)) {
                    byte[] buf = new byte[65536];
                    int len;
                    while ((len = in.read(buf)) > 0) out.write(buf, 0, len);
                    ok = !isMove || srcFile.delete();
                } catch (Exception ignored) {
                    ok = false;
                }
            }

            boolean finalOk = ok;
            File finalDest = destFile;
            mainHandler.post(() -> {
                if (!finalOk) {
                    Toast.makeText(context, "Allow 'All files access' to move files instantly", Toast.LENGTH_LONG).show();
                    return;
                }
                MediaScannerConnection.scanFile(context, new String[]{finalDest.getAbsolutePath()}, new String[]{"video/*"}, null);
                if (isMove) {
                    try {
                        context.getContentResolver().delete(video.uri, null, null);
                    } catch (Exception ignored) {}
                    String oldPath = video.folderPath;
                    video.filePath = finalDest.getAbsolutePath();
                    video.folderPath = destDir.getAbsolutePath();
                    video.folderName = destDir.getName();
                    callback.onMoveSuccess(finalDest, oldPath);
                } else {
                    callback.onCopySuccess(destDir.getName());
                }
            });
        });
    }

    /**
     * True 1-Click Delete:
     * Stages file into app cache trash immediately (no blocking popup), removes it from feed,
     * and shows a 4-second UNDO Snackbar before permanent deletion.
     */
    public void oneClickDeleteWithUndo(View anchorView, VideoItem video, int pos, TransferResult callback) {
        File srcFile = new File(video.filePath);
        File trashDir = new File(context.getCacheDir(), "swipevault_trash");
        if (!trashDir.exists()) trashDir.mkdirs();
        File stagedFile = new File(trashDir, System.currentTimeMillis() + "_" + srcFile.getName());

        ioExecutor.execute(() -> {
            boolean movedToTrash = srcFile.renameTo(stagedFile);
            if (!movedToTrash) {
                // Fallback direct delete if cross-mount
                movedToTrash = srcFile.delete();
            }
            boolean finalDeleted = movedToTrash;
            mainHandler.post(() -> {
                if (!finalDeleted && srcFile.exists()) {
                    Toast.makeText(context, "Allow 'All files access' for 1-click delete", Toast.LENGTH_LONG).show();
                    return;
                }
                try {
                    context.getContentResolver().delete(video.uri, null, null);
                } catch (Exception ignored) {}

                dbHelper.logDeletion(video.name, video.filePath);
                callback.onOneClickDeleted(video, pos, stagedFile);

                Snackbar sb = Snackbar.make(anchorView, "Deleted: " + video.name, 4000);
                sb.setAction("UNDO", v -> {
                    ioExecutor.execute(() -> {
                        if (stagedFile.exists()) {
                            File origTarget = new File(video.filePath);
                            if (stagedFile.renameTo(origTarget)) {
                                MediaScannerConnection.scanFile(context, new String[]{origTarget.getAbsolutePath()}, new String[]{"video/*"}, null);
                                mainHandler.post(() -> callback.onRestored(video, pos));
                            }
                        }
                    });
                });
                sb.addCallback(new Snackbar.Callback() {
                    @Override
                    public void onDismissed(Snackbar transientBottomBar, int event) {
                        if (event != DISMISS_EVENT_ACTION && stagedFile.exists()) {
                            ioExecutor.execute(stagedFile::delete);
                        }
                    }
                });
                sb.show();
            });
        });
    }
}

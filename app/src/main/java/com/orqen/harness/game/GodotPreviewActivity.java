package com.orqen.harness.game;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import androidx.activity.OnBackPressedCallback;
import androidx.fragment.app.FragmentActivity;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import com.orqen.harness.R;
import org.godotengine.godot.Godot;
import org.godotengine.godot.GodotFragment;
import org.godotengine.godot.GodotHost;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Private Android activity. Process isolation here contains crashes, not privileges. */
public final class GodotPreviewActivity extends FragmentActivity implements GodotHost {
    public static final int RESTART_PREVIEW = RESULT_FIRST_USER;
    public static final int UNAVAILABLE = RESULT_FIRST_USER + 1;
    public static final int VISUAL_COMPLETE = RESULT_FIRST_USER + 2;
    public static final int VISUAL_TIMEOUT = RESULT_FIRST_USER + 3;
    private static final long VISUAL_DEADLINE_MS = 30_000;
    private final Handler visualHandler = new Handler(Looper.getMainLooper());
    private long visualStarted;
    private boolean visualSmoke;
    private static final String FRAGMENT = "orqen_godot_game";
    private boolean exiting;
    private GodotFragment fragment;
    private PackAssetMount mount;
    private File activePack;

    @Override public File getFilesDir() {
        // GodotIO uses the Activity context's files directory for ordinary user:// data.
        File appFiles = super.getFilesDir();
        String projectKey = getIntent() == null ? null : getIntent().getStringExtra("projectKey");
        try {
            File base = new File(appFiles.getCanonicalFile(), "godot-saves");
            File directory = visualSmoke && activePack != null
                    ? new File(activePack.getParentFile(), "visual-saves")
                    : new File(base, projectKey != null && projectKey.matches("[0-9a-f]{64}") ? projectKey : "unassigned");
            File canonical = directory.getCanonicalFile();
            if (!canonical.equals(directory.getAbsoluteFile()) || (!canonical.isDirectory() && !canonical.mkdirs())) {
                throw new IOException("Invalid Godot save directory");
            }
            return canonical;
        } catch (IOException error) { throw new IllegalStateException(error); }
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        // Attach the read-only asset before any native engine or restored fragment opens it.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                activePack = resolvePack();
                visualSmoke = getIntent().getBooleanExtra("visualSmoke", false)
                    && new File(activePack.getParentFile(), "visual-input.json").isFile();
                mount = new PackAssetMount(getResources(), getApplication().getResources(), activePack);
            } catch (IOException | RuntimeException unavailable) {
                android.util.Log.w("OrqenGodot", "Could not mount the local preview asset", unavailable);
            }
        }
        super.onCreate(mount == null ? null : savedInstanceState);
        if (mount == null) {
            setResult(UNAVAILABLE);
            finish();
            return;
        }
        setResult(RESULT_CANCELED);
        FrameLayout root = new FrameLayout(this);
        FrameLayout game = new FrameLayout(this);
        game.setId(R.id.orqen_godot_preview_surface);
        root.addView(game, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        fragment = (GodotFragment) getSupportFragmentManager().findFragmentByTag(FRAGMENT);
        if (fragment == null) {
            fragment = new GodotFragment();
            getSupportFragmentManager().beginTransaction().add(game.getId(), fragment, FRAGMENT).commitNow();
        }
        FrameLayout controls = new FrameLayout(this);
        Button menu = new Button(this);
        menu.setText(visualSmoke ? R.string.local_godot_cancel : R.string.local_godot_controls);
        FrameLayout.LayoutParams position = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.TOP | Gravity.END);
        int inset = (int) (16 * getResources().getDisplayMetrics().density);
        position.setMargins(inset, inset, inset, 0);
        controls.addView(menu, position);
        addContentView(controls, new ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        menu.setOnClickListener(view -> handlePreviewBack());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { handlePreviewBack(); }
        });
        setFullscreen(true);
        if (visualSmoke) {
            visualStarted = SystemClock.elapsedRealtime();
            visualHandler.postDelayed(this::observeVisualProgress, 300);
        }
    }

    private void handlePreviewBack() {
        if (visualSmoke) exitPreview(RESULT_CANCELED);
        else showControls();
    }

    private boolean visualReportReady() {
        return visualSmoke && activePack != null && new File(activePack.getParentFile(), "visual.done").isFile();
    }

    private void observeVisualProgress() {
        if (exiting || isFinishing() || isDestroyed()) return;
        if (visualReportReady()) exitPreview(VISUAL_COMPLETE);
        else if (SystemClock.elapsedRealtime() - visualStarted >= VISUAL_DEADLINE_MS) exitPreview(VISUAL_TIMEOUT);
        else visualHandler.postDelayed(this::observeVisualProgress, 300);
    }

    private boolean fullscreen;
    private void setFullscreen(boolean value) {
        fullscreen = value;
        WindowInsetsControllerCompat insets = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        insets.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        if (value) insets.hide(WindowInsetsCompat.Type.systemBars());
        else insets.show(WindowInsetsCompat.Type.systemBars());
    }

    private void showControls() {
        if (exiting) return;
        CharSequence[] actions = {
            getText(R.string.local_godot_stop), getText(R.string.local_godot_restart),
            getText(fullscreen ? R.string.local_godot_leave_fullscreen : R.string.local_godot_fullscreen)
        };
        new android.app.AlertDialog.Builder(this).setTitle(R.string.local_godot_controls)
            .setItems(actions, (dialog, item) -> {
                if (item == 0) exitPreview(RESULT_CANCELED);
                else if (item == 1) exitPreview(RESTART_PREVIEW);
                else setFullscreen(!fullscreen);
            }).setNegativeButton(R.string.local_godot_close, null).show();
    }

    private void exitPreview(int result) {
        if (exiting) return;
        exiting = true;
        visualHandler.removeCallbacksAndMessages(null);
        setResult(result);
        // A closed marker only makes this disposable pack eligible for future cleanup.
        File pack = activePack;
        if (pack != null) try { new File(pack.getParentFile(), "closed").createNewFile(); }
        catch (IOException ignored) { /* cleanup can be retried later */ }
        // Deliver the Activity result before Godot destroys its renderer/process.
        finish();
    }

    @Override public void onGodotForceQuit(Godot instance) {
        runOnUiThread(() -> exitPreview(visualReportReady() ? VISUAL_COMPLETE : RESULT_CANCELED));
    }

    @Override public void onGodotRestartRequested(Godot instance) {
        // Avoid ProcessPhoenix falling back to the app's main launcher activity.
        runOnUiThread(() -> exitPreview(visualSmoke ? RESULT_CANCELED : RESTART_PREVIEW));
    }

    @Override public Activity getActivity() { return this; }

    @Override public Godot getGodot() { return fragment == null ? null : fragment.getGodot(); }

    @Override protected void onDestroy() {
        visualHandler.removeCallbacksAndMessages(null);
        super.onDestroy();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && mount != null) mount.close();
    }

    private File resolvePack() throws IOException {
            File base = new File(getApplicationInfo().dataDir, "files/godot-previews").getCanonicalFile();
            String path = getIntent().getStringExtra("pack");
            if (path == null) throw new IOException("Missing preview pack");
            File pack = new File(path).getCanonicalFile();
            if (!pack.getPath().startsWith(base.getPath() + File.separator) || !pack.isFile() || !pack.getName().equals("game.pck")) {
                throw new IOException("Invalid preview pack");
            }
            return pack;
    }

    @Override public List<String> getCommandLine() {
        List<String> args = new ArrayList<>();
        // The stock Android template accepts a resource asset, not a filesystem pack path.
        args.add("--main-pack"); args.add("res://" + PackAssetMount.ASSET);
        args.add("--log-file"); args.add(new File(activePack.getParentFile(), "runtime.log").getAbsolutePath());
        return args;
    }
}

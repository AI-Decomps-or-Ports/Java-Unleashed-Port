package unleashed.android.launcher;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.FrameLayout;

import unleashed.android.GameActivity;
import unleashed.android.R;

/**
 * PLACEHOLDER so the app builds and the game screen can be opened. TODO(Claude): replaced by the
 * real launcher (choose the game file, extract it to files/game/, options, credits).
 */
public final class LauncherActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        FrameLayout root = new FrameLayout(this);
        Button play = new Button(this);
        play.setText(R.string.launcher_placeholder_play);
        play.setOnClickListener(v -> startActivity(new Intent(this, GameActivity.class)));
        root.addView(play, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        setContentView(root);
    }
}

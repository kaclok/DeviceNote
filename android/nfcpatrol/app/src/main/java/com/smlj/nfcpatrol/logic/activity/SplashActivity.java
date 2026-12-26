package com.smlj.nfcpatrol.logic.activity;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.appcompat.app.AppCompatActivity;

import com.smlj.nfcpatrol.R;
import com.smlj.nfcpatrol.core.utils.VersionMgr;

public class SplashActivity extends AppCompatActivity {
    private static final String _TAG = "SplashActivity";
    // 版本检查是弱依赖，最多等这么久，超时直接放行进入应用
    private static final long VERSION_CHECK_TIMEOUT_MS = 5000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable timeoutTask = () -> navigate(false);
    private boolean navigated = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 某些 ROM（如华为/荣耀 EMUI）从桌面图标重进时，会在已有任务栈之上再拉起一次 LAUNCHER Activity。
        // 此时 SplashActivity 不是栈根，直接出栈即可，不能重复叠一层启动页/登录页。
        Intent launchIntent = getIntent();
        if (!isTaskRoot()
                && launchIntent != null
                && launchIntent.hasCategory(Intent.CATEGORY_LAUNCHER)
                && Intent.ACTION_MAIN.equals(launchIntent.getAction())) {
            finish();
            return;
        }

        setContentView(R.layout.activity_splash);

        try {
            VersionMgr.check(this, () -> navigate(true), () -> navigate(false));
        } catch (PackageManager.NameNotFoundException e) {
            // 取不到本地版本时不能卡在启动页
            Log.e(_TAG, "读取本地版本失败，直接进入登录页", e);
            navigate(false);
            return;
        }

        handler.postDelayed(timeoutTask, VERSION_CHECK_TIMEOUT_MS);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(timeoutTask);
        super.onDestroy();
    }

    private void navigate(boolean needUpdate) {
        if (navigated || isFinishing() || isDestroyed()) {
            return;
        }
        navigated = true;
        handler.removeCallbacks(timeoutTask);
        if (needUpdate) {
            _onNeed();
        } else {
            _onNoNeed();
        }
    }

    private void _onNeed() {
        new AlertDialog.Builder(this)
                .setTitle("发现新版本")
                .setCancelable(false) // 禁止返回键取消
                .setPositiveButton("立即更新", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        Intent intent = new Intent(Intent.ACTION_VIEW);
                        intent.setData(Uri.parse(VersionMgr.downloadUrl));
                        startActivity(intent);
                        // 如果是强制更新，退出应用
                        finish();
                    }
                })
                .setNegativeButton("退出应用", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        finish();
                    }
                })
                .create().show();
    }

    private void _onNoNeed() {
        startActivity(new Intent(this, LoginActivity.class));
        // 关键：启动页必须出栈，否则任务根一直是这个页面；
        // 退后台被系统回收/重置任务后，点桌面图标会回到这里，导致启动页反复执行甚至卡死
        finish();
    }
}

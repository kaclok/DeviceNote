package com.smlj.nfcpatrol.core.utils;

import android.app.Activity;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.util.Log;

import com.smlj.nfcpatrol.core.APIServiceDao;
import com.smlj.nfcpatrol.core.Version;
import com.smlj.nfcpatrol.core.network.ActivitySafeCallback;

import retrofit2.Call;

public class VersionMgr {
    private static final String _TAG = "VersionMgr";
    public static final String downloadUrl = "http://117.36.227.42:4177/pages/downloads/index.html";

    /**
     * 检查远程版本。
     * 注意：版本检查只是弱依赖，任何失败（网络异常、超时、返回值非法）都必须走 onNoNeed 放行，
     * 不能让启动页停在原地等待。
     */
    public static void check(Activity activity, Runnable onNeed, Runnable onNoNeed) throws PackageManager.NameNotFoundException {
        // 1. 获取本地版本
        var local = localVersion(activity);
        Log.d(_TAG, "本地版本：" + local);

        // 2. 请求远程 JSON
        var call = APIServiceDao.instance().remotePackageVersion(activity.getPackageName());
        call.enqueue(new ActivitySafeCallback<String>(activity) {
            @Override
            protected void onSafeResponse(Activity activity, Call<String> call, String remote) {
                Log.d(_TAG, "远程版本：" + remote);
                try {
                    // 3. 比较版本
                    var diff = local.compareTo(new Version(remote));
                    if (diff < 0) {
                        onNeed.run();
                    } else {
                        onNoNeed.run();
                    }
                } catch (Exception e) {
                    // 远程版本为 null 或格式不是 x.y.z 时不能让主线程崩溃，按无需更新放行
                    Log.e(_TAG, "远程版本解析失败，跳过更新检查", e);
                    onNoNeed.run();
                }
            }

            @Override
            protected void onSafeFailure(Activity activity, Call<String> call, Throwable t) {
                if (call.isCanceled()) {
                    return;
                }
                // 版本检查失败不阻塞启动
                Log.w(_TAG, "版本检查失败，跳过更新检查", t);
                onNoNeed.run();
            }
        });
    }

    public static Version localVersion(Activity activity) throws PackageManager.NameNotFoundException {
        PackageManager packageManager = activity.getPackageManager();
        PackageInfo packageInfo = packageManager.getPackageInfo(activity.getPackageName(), 0);
        if (packageInfo.versionName != null) {
            return new Version(packageInfo.versionName);
        } else {
            Log.e(_TAG, "未设置versionName");
            return new Version("0.0.0");
        }
    }
}

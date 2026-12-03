package com.smlj.nfcpatrol.logic.activity;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.webkit.WebView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.smlj.nfcpatrol.R;
import com.smlj.nfcpatrol.core.network.ActivitySafeCallback;
import com.smlj.nfcpatrol.core.network.PageSerializable;
import com.smlj.nfcpatrol.logic.network.NFCPatrol.LineInfo;
import com.smlj.nfcpatrol.logic.network.NFCPatrol.TNFCPatrolPoint;
import com.smlj.nfcpatrol.logic.network.NFCPatrol.api.NFCPatrolDao;

import java.util.ArrayList;

import retrofit2.Call;

public class MainActivity extends AppCompatActivity implements LineAdapter.OnItemClickListener {
    private ActivityResultLauncher<Intent> nfcLauncher;
    private String selectedZzId;
    private Call<ArrayList<LineInfo>> callLines;
    private LineAdapter lineAdapter = new LineAdapter();
    private RecyclerView recyclerView;
    private LineInfo selectedLine;
    private View loadingView;
    private TextView emptyView;
    // 只有提交/巡检后返回才需要重新拉取，避免每次 onResume 都白等一次网络
    private boolean needRefresh = false;

    @SuppressLint("SetTextI18n")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        // 获取手机上webview的版本
        // 此API要求Android 7.0（API 24）及以上
        String version = "";
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
            var wv = WebView.getCurrentWebViewPackage();
            if (wv != null) {
                version = wv.versionName;
            }
        } else {
            // 对于Android 7.0以下的设备，WebView是系统组件，版本通常与系统绑定
            version = "System WebView (Pre-N)";
        }
        Log.d("===========", "WebView versionName: " + version);

        nfcLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), this::handleNfcResult);

        selectedZzId = getIntent().getStringExtra("zzId");
        var zzName = getIntent().getStringExtra("zzName");
        var deptName = getIntent().getStringExtra("deptName");
        var person = getIntent().getStringExtra("person");

        var btnWebview = findViewById(R.id.btn_webview);
        btnWebview.setOnClickListener(v -> {
            /*String url = "http://117.36.227.42:4177/pages/ai_entry/index.html";
            Intent intent = new Intent(this, WebViewActivity.class);
            intent.putExtra("url", url);
            startActivity(intent);*/
            Refresh(selectedZzId);
        });

        TextView tv_title = findViewById(R.id.tv_title);
        tv_title.setText(zzName + " / " + deptName + " / " + person);

        recyclerView = findViewById(R.id.rv_line_list);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        lineAdapter = new LineAdapter();
        lineAdapter.setOnItemClickListener(this);
        // adapter 只设置一次，后续刷新走 notifyDataSetChanged，保留 RecycledViewPool
        recyclerView.setAdapter(lineAdapter);

        loadingView = findViewById(R.id.layout_loading);
        emptyView = findViewById(R.id.tv_empty);

        // 首次加载放这里，onResume 不再无条件刷新，避免连点/返回时重复请求
        Refresh(selectedZzId);
    }

    @Override
    protected void onResume() {
        super.onResume();

        if (needRefresh) {
            needRefresh = false;
            Refresh(selectedZzId);
        }
    }

    private void showLoading(boolean show) {
        if (loadingView != null) {
            loadingView.setVisibility(show ? View.VISIBLE : View.GONE);
        }
        if (show && emptyView != null) {
            emptyView.setVisibility(View.GONE);
        }
    }

    private void Refresh(String zzId) {
        if (callLines != null) {
            // 避免连续点击引起上次回包刷新本次UI
            callLines.cancel();
        }

        showLoading(true);
        callLines = NFCPatrolDao.instance().queryLinesByDept(zzId);
        callLines.enqueue(new ActivitySafeCallback<ArrayList<LineInfo>>(this) {
            @Override
            protected void onSafeResponse(Activity activity, Call<ArrayList<LineInfo>> call, ArrayList<LineInfo> resp) {
                var ls = resp;
                boolean isEmpty = (ls == null || ls.isEmpty());

                lineAdapter.setList(ls);
                lineAdapter.notifyDataSetChanged();
                if (emptyView != null) {
                    emptyView.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
                }
                showLoading(false);
            }

            @Override
            protected void onSafeFailure(Activity activity, Call<ArrayList<LineInfo>> call, Throwable t) {
                // 主动取消（切换/连续刷新）不算失败，不要清掉加载态
                if (call.isCanceled()) {
                    return;
                }
                showLoading(false);
                Toast toast = Toast.makeText(activity, "巡检计划加载失败：" + (t.getMessage() == null ? "网络异常" : t.getMessage()), Toast.LENGTH_LONG);
                toast.setGravity(Gravity.CENTER, 0, 0);
                toast.show();
            }
        });
    }

    @Override
    public void onBtnStatusClicked(LineInfo line) {
        var pointIds = line.getLine().getPointids();
        if (pointIds == null || pointIds.length == 0) {
            Toast toast = Toast.makeText(this, "当前路线未配置巡检点", Toast.LENGTH_SHORT);
            toast.setGravity(Gravity.CENTER, 0, 0);
            toast.show();
        } else {
            Intent intent = new Intent(this, PointsActivity.class);
            intent.putExtra("line", line);
            intent.putExtra("person", getIntent().getStringExtra("person"));
            intent.putExtra("deptId", getIntent().getStringExtra("deptId"));
            intent.putExtra("deptName", getIntent().getStringExtra("deptName"));
            // 从位号页返回后已巡检数可能变化，标记一次刷新
            needRefresh = true;
            startActivity(intent);
        }
    }

    @Override
    public void onBtnScanClicked(LineInfo line) {
        this.selectedLine = line;

        Intent intent = new Intent(this, NFCScanActivity.class);
        nfcLauncher.launch(intent);
    }

    private void handleNfcResult(ActivityResult result) {
        if (result.getResultCode() == Activity.RESULT_OK) {
            Intent data = result.getData();
            if (data != null) {
                String rfId = data.getStringExtra("rfId");

                Call<PageSerializable<TNFCPatrolPoint>> callPoints = NFCPatrolDao.instance().queryPoints(rfId);
                callPoints.enqueue(new ActivitySafeCallback<PageSerializable<TNFCPatrolPoint>>(MainActivity.this) {
                    @Override
                    protected void onSafeResponse(Activity activity, Call<PageSerializable<TNFCPatrolPoint>> call, PageSerializable<TNFCPatrolPoint> resp) {
                        var ls = resp.getList();
                        if (ls == null || ls.isEmpty()) {
                            Toast toast = Toast.makeText(activity, "该NFC标签未注册或者不合法", Toast.LENGTH_SHORT);
                            toast.setGravity(Gravity.CENTER, 0, 0);
                            toast.show();
                        } else {
                            var point = ls.get(0);
                            if (selectedLine != null && point.getLineid() != selectedLine.getLine().getId()) {
                                Toast toast = Toast.makeText(activity, "该NFC标签非选中路线的巡检点", Toast.LENGTH_SHORT);
                                toast.setGravity(Gravity.CENTER, 0, 0);
                                toast.show();
                            } else {
                                Intent intent = new Intent(activity, InspectionActivity.class);
                                intent.putExtra("point", point);
                                intent.putExtra("person", getIntent().getStringExtra("person"));
                                intent.putExtra("deptId", getIntent().getStringExtra("deptId"));
                                intent.putExtra("deptName", getIntent().getStringExtra("deptName"));
                                // 巡检提交后返回，需要刷新已巡检数
                                needRefresh = true;
                                startActivity(intent);
                            }
                        }
                    }
                });
            }
        }
    }
}
package com.smlj.nfcpatrol.logic.activity;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.smlj.nfcpatrol.R;
import com.smlj.nfcpatrol.core.network.ActivitySafeCallback;
import com.smlj.nfcpatrol.logic.UserSession;
import com.smlj.nfcpatrol.logic.network.NFCPatrol.LineInfo;
import com.smlj.nfcpatrol.logic.network.NFCPatrol.RecordInfo;
import com.smlj.nfcpatrol.logic.network.NFCPatrol.TNFCPatrolPoint;
import com.smlj.nfcpatrol.logic.network.NFCPatrol.api.NFCPatrolDao;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

import retrofit2.Call;

public class PointsActivity extends AppCompatActivity {
    private LineInfo lineInfo;
    private PointAdapter pointAdapter = new PointAdapter();
    private RecyclerView recyclerView;
    private Call<ArrayList<RecordInfo>> call;
    private TNFCPatrolPoint point;
    private View loadingView;
    private TextView emptyView;

    private ActivityResultLauncher<Intent> nfcLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_points);
        // 页头渐变延伸到状态栏下方，状态栏图标用浅色
        View header = findViewById(R.id.header);
        final int headerPaddingTop = header.getPaddingTop();
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, 0, systemBars.right, systemBars.bottom);
            header.setPaddingRelative(header.getPaddingStart(), headerPaddingTop + systemBars.top,
                    header.getPaddingEnd(), header.getPaddingBottom());
            return insets;
        });
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView()).setAppearanceLightStatusBars(false);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            lineInfo = getIntent().getSerializableExtra("line", LineInfo.class);
        } else {
            lineInfo = (LineInfo) getIntent().getSerializableExtra("line");
        }

        var btnWebview = findViewById(R.id.btn_webview);
        btnWebview.setOnClickListener(v -> refresh());

        // 页头：标题与路线列表页一致（装置/班组/操作者），下方附加路线名/何时开始/点位数
        TextView tv_title = findViewById(R.id.tv_title);
        TextView tv_line_meta = findViewById(R.id.tv_line_meta);

        tv_title.setText(UserSession.displayPath(this));

        var line = lineInfo == null ? null : lineInfo.getLine();
        String lineName = (line == null || line.getLinename() == null) ? "--" : line.getLinename();

        Date time = lineInfo == null ? null : lineInfo.getTime();
        String timeText = time == null ? "--" : new SimpleDateFormat("MM-dd HH时开始", Locale.CHINA).format(time);
        int totalPoints = (line == null || line.getPointids() == null) ? 0 : line.getPointids().length;
        tv_line_meta.setText(getString(R.string.line_meta, lineName, timeText, totalPoints));

        // 注册NFC扫描启动器
        // 结果回调
        nfcLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                this::handleNfcResult
        );

        recyclerView = findViewById(R.id.rv_point_list);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));

        loadingView = findViewById(R.id.layout_loading);
        emptyView = findViewById(R.id.tv_empty);

        pointAdapter = new PointAdapter();
        pointAdapter.setOnItemClickListener(pointRecord -> {
            point = pointRecord.getPoint();
            if (istest) {
                // 测试模式：跳过 NFC 扫描直接进入录入页
                openInspection();
            } else {
                Intent intent = new Intent(this, NFCScanActivity.class);
                nfcLauncher.launch(intent);
            }
        });
        // adapter 只设置一次，后续刷新走 notifyDataSetChanged，保留 RecycledViewPool
        recyclerView.setAdapter(pointAdapter);
    }

    @Override
    protected void onResume() {
        super.onResume();

        refresh();
    }

    private void showLoading(boolean show) {
        if (loadingView != null) {
            loadingView.setVisibility(show ? View.VISIBLE : View.GONE);
        }
        if (show && emptyView != null) {
            emptyView.setVisibility(View.GONE);
        }
    }

    private void refresh() {
        if (call != null) {
            call.cancel();
        }
        if (lineInfo == null || lineInfo.getLine() == null) {
            showLoading(false);
            pointAdapter.setList(new ArrayList<>());
            pointAdapter.notifyDataSetChanged();
            if (emptyView != null) {
                emptyView.setVisibility(View.VISIBLE);
            }
            return;
        }

        var lineId = lineInfo.getLine().getId();
        var sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        showLoading(true);
        call = NFCPatrolDao.instance().queryPointsInfoByLine(lineId, sdf.format(lineInfo.getTime()));
        call.enqueue(new ActivitySafeCallback<ArrayList<RecordInfo>>(this) {
            @Override
            protected void onSafeResponse(Activity activity, Call<ArrayList<RecordInfo>> call, ArrayList<RecordInfo> resp) {
                var ls = resp;
                boolean isEmpty = (ls == null || ls.isEmpty());
                pointAdapter.setList(ls);
                pointAdapter.notifyDataSetChanged();
                if (emptyView != null) {
                    emptyView.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
                }
                showLoading(false);
            }

            @Override
            protected void onSafeFailure(Activity activity, Call<ArrayList<RecordInfo>> call, Throwable t) {
                // 主动取消（返回/连续刷新）不算失败，不要清掉加载态
                if (call.isCanceled()) {
                    return;
                }
                showLoading(false);
                Toast toast = Toast.makeText(activity, "巡检点加载失败：" + (t.getMessage() == null ? "网络异常" : t.getMessage()), Toast.LENGTH_LONG);
                toast.setGravity(Gravity.CENTER, 0, 0);
                toast.show();
            }
        });
    }

    private boolean istest = false;

    private void handleNfcResult(ActivityResult result) {
        if (result.getResultCode() == Activity.RESULT_OK) {
            Intent data = result.getData();
            if (data != null) {
                String rfId = data.getStringExtra("rfId");
                //rfId = "0461A41A647380"; // 0422D01A647381

                if (point != null) {
                    if (!point.getRfid().equals(rfId)) {
                        Toast toast = Toast.makeText(this, "请扫描选中巡检点的NFC标签", Toast.LENGTH_SHORT);
                        toast.setGravity(Gravity.CENTER, 0, 0);
                        toast.show();
                    } else {
                        openInspection();
                    }
                }
            }
        }
    }

    private void openInspection() {
        Intent intent = new Intent(this, InspectionActivity.class);
        intent.putExtra("point", point);
        if (lineInfo != null && lineInfo.getLine() != null) {
            intent.putExtra("lineName", lineInfo.getLine().getLinename());
        }
        startActivity(intent);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (call != null) {
            call.cancel();
        }
    }
}

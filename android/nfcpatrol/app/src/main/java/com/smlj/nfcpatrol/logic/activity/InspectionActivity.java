package com.smlj.nfcpatrol.logic.activity;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.gson.Gson;
import com.smlj.nfcpatrol.R;
import com.smlj.nfcpatrol.core.network.ActivitySafeCallback;
import com.smlj.nfcpatrol.core.network.PageSerializable;
import com.smlj.nfcpatrol.logic.UserSession;
import com.smlj.nfcpatrol.logic.network.NFCPatrol.TNFCPatrolPoint;
import com.smlj.nfcpatrol.logic.network.NFCPatrol.TNFCPatrolPosition;
import com.smlj.nfcpatrol.logic.network.NFCPatrol.api.NFCPatrolDao;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import retrofit2.Call;

/**
 * NFC 巡检录入页面（按位号录入）。
 * <p>
 * 交互：
 * 1. 列表只展示 位号 + 位号名称，右侧显示"已填写 / 未填写"；
 * 2. 点击任意一行 → 右侧半屏抽屉滑出，录入该位号的巡检数据；
 * 3. 抽屉内：振动(mm/s)、温度(℃) 必填数字；是否油位异常 / 是否异响 / 是否漏点 必填单选；其他情况选填多行文本；
 * 4. 抽屉"确定"→ 校验并把数据存进内存 Map，同时刷新该行状态；
 * 5. 主界面"提交"→ 要求所有位号都已录入，再整体上传 JSON。
 */
public class InspectionActivity extends AppCompatActivity {
    private static final String TAG = "InspectionActivity";
    private static final long DRAWER_ANIM_MS = 220L;

    /**
     * 位号列表每页条数
     */
    private static final int PAGE_SIZE = 10;

    private TNFCPatrolPoint point;
    private Call<PageSerializable<TNFCPatrolPosition>> call;

    private String person;
    private String deptId;
    private String lineName;
    private TextView tvOperator;
    private TextView tvProgress;

    /**
     * 当前页的位号列表（与 adapter 共享同一个实例，刷新时原地更新）
     */
    private final ArrayList<TNFCPatrolPosition> positions = new ArrayList<>();

    /**
     * 已录入的位号数据，key = TNFCPatrolPosition.id。
     * 跨页保留，翻页不会丢失。
     */
    private final Map<String, PositionForm> forms = new LinkedHashMap<>();

    private PositionAdapter adapter;
    private RecyclerView recyclerView;

    // ===== 分页 =====
    private int pageNum = 1;
    private int totalPages = 1;
    private long total;
    private TextView btnPrevPage;
    private TextView btnNextPage;
    private TextView tvPageInfo;

    // ===== 抽屉相关 =====
    private View scrim;
    private LinearLayout drawerPanel;
    private TextView tvDrawerPos;
    private TextView tvDrawerPosName;
    private EditText etVibration;
    private EditText etTemperature;
    private EditText etOther;
    private RadioGroup rgOilNormal;
    private RadioGroup rgAbnormalNoise;
    private RadioGroup rgMissingPoint;

    /**
     * 当前正在编辑的位号
     */
    private TNFCPatrolPosition editing;

    /**
     * 抽屉是否已经移到屏幕外（首次布局后才能拿到真实宽度）
     */
    private boolean drawerOffscreenReady;

    @SuppressLint("SetTextI18n")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_inspection);

        // 页头渐变延伸到状态栏下方；抽屉头部同样让出状态栏高度
        View header = findViewById(R.id.header);
        final int headerTop = header.getPaddingTop();
        View drawerHeader = findViewById(R.id.drawerHeader);
        final int drawerHeaderTop = drawerHeader.getPaddingTop();
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, 0, bars.right, bars.bottom);
            header.setPaddingRelative(header.getPaddingStart(), headerTop + bars.top,
                    header.getPaddingEnd(), header.getPaddingBottom());
            drawerHeader.setPaddingRelative(drawerHeader.getPaddingStart(), drawerHeaderTop + bars.top,
                    drawerHeader.getPaddingEnd(), drawerHeader.getPaddingBottom());
            return insets;
        });
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView()).setAppearanceLightStatusBars(false);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            point = getIntent().getSerializableExtra("point", TNFCPatrolPoint.class);
        } else {
            point = (TNFCPatrolPoint) getIntent().getSerializableExtra("point");
        }

        person = UserSession.person(this);
        deptId = UserSession.deptId(this);
        lineName = getIntent().getStringExtra("lineName");

        initHeader();

        initList();
        initPager();
        initDrawer();
        initOtherResize();
        initSubmit();
        initBackPressed();
    }

    /**
     * 页头展示：巡检路线名/巡检点名，第二行 操作者：装置/班组/姓名。
     */
    @SuppressLint("SetTextI18n")
    private void initHeader() {
        TextView tvLineName = findViewById(R.id.tvLineName);
        tvOperator = findViewById(R.id.tvOperator);
        tvProgress = findViewById(R.id.tvProgress);

        String pointName = point == null ? null : point.getPointname();
        String placeholder = getString(R.string.insp_pos_name_placeholder);
        tvLineName.setText(getString(R.string.insp_line_point,
                TextUtils.isEmpty(lineName) ? placeholder : lineName,
                TextUtils.isEmpty(pointName) ? placeholder : pointName));

        String zzName = UserSession.zzName(this);
        String deptName = UserSession.deptName(this);
        if (TextUtils.isEmpty(zzName)) {
            zzName = placeholder;
        }
        if (TextUtils.isEmpty(deptName)) {
            deptName = placeholder;
        }
        String name = TextUtils.isEmpty(person) ? placeholder : person;
        tvOperator.setText(getString(R.string.insp_operator_prefix, zzName + " / " + deptName + " / " + name));

        updateProgress();
    }

    private void updateProgress() {
        if (tvProgress != null) {
            tvProgress.setText(getString(R.string.insp_progress, forms.size(), total));
        }
    }

    // ==================== 列表 ====================

    private void initList() {
        adapter = new PositionAdapter();

        recyclerView = findViewById(R.id.rvPositions);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        recyclerView.setAdapter(adapter);

        adapter.setOnItemClickListener(this::openDrawer);
    }

    // ==================== 分页 ====================

    private void initPager() {
        btnPrevPage = findViewById(R.id.btnPrevPage);
        btnNextPage = findViewById(R.id.btnNextPage);
        tvPageInfo = findViewById(R.id.tvPageInfo);

        btnPrevPage.setOnClickListener(v -> {
            if (pageNum > 1) {
                refresh(pageNum - 1);
            }
        });

        btnNextPage.setOnClickListener(v -> {
            if (pageNum < totalPages) {
                refresh(pageNum + 1);
            }
        });

        updatePager();
    }

    private void updatePager() {
        tvPageInfo.setText(getString(R.string.insp_page_info, pageNum, totalPages)
                + " · " + getString(R.string.insp_page_total, total));

        boolean canPrev = pageNum > 1;
        boolean canNext = pageNum < totalPages;

        btnPrevPage.setEnabled(canPrev);
        btnPrevPage.setAlpha(canPrev ? 1f : 0.35f);

        btnNextPage.setEnabled(canNext);
        btnNextPage.setAlpha(canNext ? 1f : 0.35f);
    }

    @Override
    protected void onResume() {
        super.onResume();

        refresh(pageNum);
    }

    private void refresh(int page) {
        if (call != null) {
            call.cancel();
        }

        String rfid = point.getRfid();
        // rfid = "044AA61A647380"; // TODO 调试用固定 rfid，联调完成后删除这一行

        final int requestPage = Math.max(1, page);

        call = NFCPatrolDao.instance().queryPositions(rfid, requestPage, PAGE_SIZE);
        call.enqueue(new ActivitySafeCallback<PageSerializable<TNFCPatrolPosition>>(this) {
            @Override
            protected void onSafeResponse(Activity activity, Call<PageSerializable<TNFCPatrolPosition>> call, PageSerializable<TNFCPatrolPosition> resp) {
                positions.clear();

                List<? extends TNFCPatrolPosition> list = resp == null ? null : resp.getList();
                if (list != null) {
                    positions.addAll(list);
                }

                total = resp == null ? 0L : resp.getTotal();
                pageNum = requestPage;
                totalPages = total <= 0 ? 1 : (int) Math.ceil(total / (double) PAGE_SIZE);

                // 序号由前端生成且跨页连续：第 N 页第一条的序号为 (N-1)*PAGE_SIZE + 1
                adapter.setData(positions, forms, (requestPage - 1) * PAGE_SIZE);
                updatePager();
                updateProgress();
                recyclerView.scrollToPosition(0);

                if (positions.isEmpty()) {
                    showToast(getString(R.string.insp_position_empty));
                }
            }

            @Override
            protected void onSafeFailure(Activity activity, Call<PageSerializable<TNFCPatrolPosition>> call, Throwable t) {
                // Refresh 时主动 cancel 上一个请求会走到这里，避免误报
                if (call.isCanceled()) {
                    return;
                }

                Log.e(TAG, "查询位号失败 queryPositions", t);
                showToast(getString(R.string.insp_load_failed, String.valueOf(t.getMessage())));
            }
        });
    }

    // ==================== 抽屉 ====================

    private void initDrawer() {
        scrim = findViewById(R.id.vScrim);
        drawerPanel = findViewById(R.id.drawerPanel);
        tvDrawerPos = findViewById(R.id.tvDrawerPos);
        tvDrawerPosName = findViewById(R.id.tvDrawerPosName);
        etVibration = findViewById(R.id.etVibration);
        etTemperature = findViewById(R.id.etTemperature);
        etOther = findViewById(R.id.etOther);
        rgOilNormal = findViewById(R.id.rgOilNormal);
        rgAbnormalNoise = findViewById(R.id.rgAbnormalNoise);
        rgMissingPoint = findViewById(R.id.rgMissingPoint);

        scrim.setOnClickListener(v -> closeDrawer());
        findViewById(R.id.btnCloseDrawer).setOnClickListener(v -> closeDrawer());
        findViewById(R.id.btnSaveForm).setOnClickListener(v -> saveCurrentForm());

        // 首次布局完成后把抽屉整体平移到屏幕右侧之外，之后靠 translationX 做滑入/滑出
        drawerPanel.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
            @Override
            public void onGlobalLayout() {
                if (drawerPanel.getWidth() > 0) {
                    drawerPanel.setTranslationX(drawerPanel.getWidth());
                    drawerOffscreenReady = true;
                    drawerPanel.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                }
            }
        });
    }

    /**
     * 让"其他情况"多行文本框支持上下拖拽调整高度。
     * 手柄在 EditText 下方，按下时禁止 NestedScrollView 拦截事件，否则滑动会被父容器抢走。
     */
    private void initOtherResize() {
        final int minHeight = dp(96);
        final int maxHeight = Math.min(dp(320), getResources().getDisplayMetrics().heightPixels / 2);

        findViewById(R.id.vResizeHandle).setOnTouchListener(new View.OnTouchListener() {
            private float downRawY;
            private int startHeight;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downRawY = event.getRawY();
                        startHeight = etOther.getHeight() > 0 ? etOther.getHeight() : minHeight;
                        disallowParentIntercept(v, true);
                        return true;

                    case MotionEvent.ACTION_MOVE: {
                        int target = (int) (startHeight + (event.getRawY() - downRawY));
                        target = Math.max(minHeight, Math.min(maxHeight, target));

                        ViewGroup.LayoutParams lp = etOther.getLayoutParams();
                        if (lp.height != target) {
                            lp.height = target;
                            etOther.setLayoutParams(lp);
                        }
                        return true;
                    }

                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        disallowParentIntercept(v, false);
                        return true;

                    default:
                        return false;
                }
            }
        });
    }

    private void disallowParentIntercept(View child, boolean disallow) {
        if (child.getParent() instanceof ViewGroup) {
            ((ViewGroup) child.getParent()).requestDisallowInterceptTouchEvent(disallow);
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void openDrawer(TNFCPatrolPosition position) {
        if (position == null) {
            return;
        }

        // 首次布局还没完成时拿不到抽屉宽度，等下一帧再试
        if (!ensureDrawerOffscreen()) {
            drawerPanel.post(() -> openDrawer(position));
            return;
        }

        editing = position;

        tvDrawerPos.setText(TextUtils.isEmpty(position.getPos()) ? getString(R.string.insp_pos_name_placeholder) : position.getPos());
        tvDrawerPosName.setText(TextUtils.isEmpty(position.getPos_name()) ? getString(R.string.insp_pos_name_placeholder) : position.getPos_name());

        bindForm(forms.get(position.getId()));

        scrim.setVisibility(View.VISIBLE);
        scrim.setAlpha(0f);
        drawerPanel.setVisibility(View.VISIBLE);

        drawerPanel.animate()
                .translationX(0f)
                .setDuration(DRAWER_ANIM_MS)
                .setInterpolator(new DecelerateInterpolator())
                .start();

        scrim.animate()
                .alpha(1f)
                .setDuration(DRAWER_ANIM_MS)
                .start();
    }

    private void closeDrawer() {
        hideKeyboard();
        editing = null;

        int width = drawerPanel.getWidth();

        drawerPanel.animate()
                .translationX(width)
                .setDuration(DRAWER_ANIM_MS)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> drawerPanel.setVisibility(View.INVISIBLE))
                .start();

        scrim.animate()
                .alpha(0f)
                .setDuration(DRAWER_ANIM_MS)
                .withEndAction(() -> scrim.setVisibility(View.GONE))
                .start();
    }

    private boolean isDrawerOpen() {
        return drawerPanel != null && drawerPanel.getVisibility() == View.VISIBLE;
    }

    /**
     * 保证抽屉已经移到屏幕外，返回 false 表示还没拿到宽度。
     */
    private boolean ensureDrawerOffscreen() {
        if (drawerOffscreenReady) {
            return true;
        }

        if (drawerPanel.getWidth() <= 0) {
            return false;
        }

        drawerPanel.setTranslationX(drawerPanel.getWidth());
        drawerOffscreenReady = true;
        return true;
    }

    /**
     * 把已保存的数据回填到表单；传 null 表示清空。
     */
    private void bindForm(PositionForm form) {
        if (form == null) {
            etVibration.setText("");
            etTemperature.setText("");
            etOther.setText("");
            rgOilNormal.clearCheck();
            rgAbnormalNoise.clearCheck();
            rgMissingPoint.clearCheck();
            return;
        }

        etVibration.setText(form.getVibration());
        etTemperature.setText(form.getTemperature());
        etOther.setText(form.getOther());

        // 注意：UI 问的是「是否油位正常」，而字段 oilAbNormal 表示「油位异常」，语义相反，回填时要取反
        rgOilNormal.check(form.isOilAbNormal() ? R.id.rbOilNormalNo : R.id.rbOilNormalYes);
        rgAbnormalNoise.check(form.isAbnormalNoise() ? R.id.rbNoiseYes : R.id.rbNoiseNo);
        rgMissingPoint.check(form.isMissingPoint() ? R.id.rbLeakYes : R.id.rbLeakNo);
    }

    /**
     * 校验抽屉表单并保存到内存，然后关闭抽屉。
     */
    private void saveCurrentForm() {
        if (editing == null) {
            return;
        }

        String vibration = etVibration.getText().toString().trim();
        if (TextUtils.isEmpty(vibration)) {
            showToast(getString(R.string.insp_err_vibration));
            etVibration.requestFocus();
            return;
        }
        Float vibrationValue = parseFloatOrNull(vibration);
        if (vibrationValue == null) {
            showToast(getString(R.string.insp_err_vibration_number));
            etVibration.requestFocus();
            return;
        }

        String temperature = etTemperature.getText().toString().trim();
        if (TextUtils.isEmpty(temperature)) {
            showToast(getString(R.string.insp_err_temperature));
            etTemperature.requestFocus();
            return;
        }
        Float temperatureValue = parseFloatOrNull(temperature);
        if (temperatureValue == null) {
            showToast(getString(R.string.insp_err_temperature_number));
            etTemperature.requestFocus();
            return;
        }

        int oilNormal = rgOilNormal.getCheckedRadioButtonId();
        if (oilNormal == View.NO_ID) {
            showToast(getString(R.string.insp_err_oil_normal));
            return;
        }

        int abnormalNoise = rgAbnormalNoise.getCheckedRadioButtonId();
        if (abnormalNoise == View.NO_ID) {
            showToast(getString(R.string.insp_err_abnormal_noise));
            return;
        }

        int missingPoint = rgMissingPoint.getCheckedRadioButtonId();
        if (missingPoint == View.NO_ID) {
            showToast(getString(R.string.insp_err_missing_point));
            return;
        }

        PositionForm form = new PositionForm();
        form.setPositionId(editing.getId());
        form.setPos(editing.getPos());
        form.setPosName(editing.getPos_name());
        form.setVibration(vibration);
        form.setTemperature(temperature);
        // UI 问的是「是否油位正常」，选「否」才代表油位异常
        form.setOilAbNormal(oilNormal == R.id.rbOilNormalNo);
        form.setAbnormalNoise(abnormalNoise == R.id.rbNoiseYes);
        form.setMissingPoint(missingPoint == R.id.rbLeakYes);
        form.setOther(etOther.getText().toString().trim());

        forms.put(editing.getId(), form);
        adapter.notifyFormChanged(editing);
        updateProgress();

        TNFCPatrolPosition saved = editing;
        closeDrawer();

        showToast(getString(R.string.insp_saved, TextUtils.isEmpty(saved.getPos()) ? "" : saved.getPos()));
    }

    /**
     * 解析为 Float，仅用于校验输入是否是可接受的数字。
     * <p>
     * 实际入库保留用户原始输入的字符串（后端 PositionForm 是 Float，Hutool 会自动把
     * "1.2" 转成 1.2f），所以这里只做合法性判断，非法或超出 float 范围（Infinity / NaN）返回 null。
     */
    private Float parseFloatOrNull(String text) {
        try {
            float value = Float.parseFloat(text);
            return Float.isFinite(value) ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // ==================== 提交 ====================

    private void initSubmit() {
        findViewById(R.id.btnSubmit).setOnClickListener(v -> submitAll());
    }

    private void submitAll() {
        if (total <= 0) {
            showToast(getString(R.string.insp_position_empty));
            return;
        }

        // 分页后当前列表只包含本页数据，因此用服务端返回的总数来判断跨页的填写完整度
        int missing = (int) Math.max(0L, total - forms.size());
        if (missing > 0) {
            showToast(getString(R.string.insp_err_incomplete, missing));
            return;
        }

        // 提交已录入的全部位号（可能跨越多页）
        ArrayList<PositionForm> payload = new ArrayList<>(forms.values());

        String json = new Gson().toJson(payload);

        NFCPatrolDao.instance().addRecord3(point.getRfid(), person, deptId, json).enqueue(new ActivitySafeCallback<Void>(this) {
            @Override
            protected void onSafeResponse(Activity activity, Call<Void> call, Void resp) {
                showToast(getString(R.string.insp_submit_success));
                finish();
            }

            @Override
            protected void onSafeFailure(Activity activity, Call<Void> call, Throwable t) {
                if (call.isCanceled()) {
                    return;
                }

                Log.e(TAG, "提交巡检记录失败 addRecord3", t);
                showToast(getString(R.string.insp_submit_failed, String.valueOf(t.getMessage())));
            }
        });
    }

    // ==================== 其他 ====================

    private void initBackPressed() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (isDrawerOpen()) {
                    closeDrawer();
                    return;
                }

                setEnabled(false);
                getOnBackPressedDispatcher().onBackPressed();
            }
        });
    }

    private void hideKeyboard() {
        View focus = getCurrentFocus();
        if (focus == null) {
            return;
        }

        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
        }
    }

    private void showToast(String text) {
        Toast toast = Toast.makeText(this, text, Toast.LENGTH_SHORT);
        toast.setGravity(Gravity.CENTER, 0, 0);
        toast.show();
    }
}

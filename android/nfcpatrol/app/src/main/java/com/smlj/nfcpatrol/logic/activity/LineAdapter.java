package com.smlj.nfcpatrol.logic.activity;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.smlj.nfcpatrol.R;
import com.smlj.nfcpatrol.logic.network.NFCPatrol.LineInfo;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class LineAdapter extends RecyclerView.Adapter<LineAdapter.ViewHolder> {
    // 复用同一个 formatter，避免每次绑定都 new（onBind 会被频繁调用）
    private static final SimpleDateFormat TIME_FMT = new SimpleDateFormat("yyyy-MM-dd HH", Locale.CHINA);

    private List<LineInfo> list;

    // ① 创建 ViewHolder
    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_patrol_line, parent, false);

        return new ViewHolder(view);
    }

    // ② 绑定数据（你问的重点就在这）
    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        LineInfo line = list.get(position);

        // 左侧文字
        holder.tv_title.setText((position + 1) + ": " + line.getLine().getLinename());

        // 周期开始时间可能为 null（计划开始时间还没到），这里做空值保护
        Date startTime = line.getTime();
        String startText = startTime == null ? "--" : TIME_FMT.format(startTime) + "时开始";
        holder.tv_time.setText(startText + " · " + (int) (line.getLine().getCycle()) + "h");

        var finishCnt = line.getFinishCnt();
        var pointIds = line.getLine().getPointids();
        var totalCnt = pointIds == null ? 0 : pointIds.length;
        String status = "已完成";
        int resid = R.drawable.bg_status_done;
        int colorRes = R.color.green_deep;
        if (finishCnt == 0) {
            status = "待巡检";
            resid = R.drawable.bg_status_pending;
            colorRes = R.color.amber_deep;
        } else if (finishCnt < totalCnt) {
            status = "巡检中";
            resid = R.drawable.bg_status_progress;
            colorRes = R.color.blue_deep;
        }
        holder.tv_status.setText(status);
        holder.tv_status.setBackgroundResource(resid);
        holder.tv_status.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), colorRes));
        holder.tv_status.setOnClickListener(v -> {
            if (listener != null) {
                listener.onBtnStatusClicked(line);
            }
        });

        holder.iv_scan.setOnClickListener(v -> {
            if (listener != null) {
                listener.onBtnScanClicked(line);
            }
        });
    }

    @Override
    public int getItemCount() {
        return list == null ? 0 : list.size();
    }

    // ③ ViewHolder
    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tv_title;
        TextView tv_time;
        ImageView iv_scan;
        TextView tv_status;

        ViewHolder(@NonNull View v) {
            super(v);

            tv_title = v.findViewById(R.id.tv_title);
            tv_time = v.findViewById(R.id.tv_time);
            tv_status = v.findViewById(R.id.tv_status);
            iv_scan = v.findViewById(R.id.iv_scan);
        }
    }

    // ④ 点击回调（推荐）
    public interface OnItemClickListener {
        void onBtnStatusClicked(LineInfo line);
        void onBtnScanClicked(LineInfo line);
    }

    private OnItemClickListener listener;

    public void setOnItemClickListener(OnItemClickListener listener) {
        this.listener = listener;
    }
}

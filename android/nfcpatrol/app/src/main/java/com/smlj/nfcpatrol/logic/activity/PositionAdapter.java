package com.smlj.nfcpatrol.logic.activity;

import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.smlj.nfcpatrol.R;
import com.smlj.nfcpatrol.logic.network.NFCPatrol.TNFCPatrolPosition;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 位号列表适配器：每项显示 位号 + 位号名称，右侧显示"已填写/未填写"。
 * 点击整行回调给 Activity，由 Activity 打开右侧抽屉录入数据。
 */
public class PositionAdapter extends RecyclerView.Adapter<PositionAdapter.ViewHolder> {
    private List<TNFCPatrolPosition> list = new ArrayList<>();
    private Map<String, PositionForm> formMap = new HashMap<>();

    /**
     * 当前页第一条数据在全量列表中的下标（从 0 开始）。
     * 序号 = startIndex + position + 1，分页后序号能跨页连续。
     */
    private int startIndex = 0;

    private OnItemClickListener listener;

    /**
     * formMap 由 Activity 持有并共享，这里只读，用于判断某个位号是否已录入。
     *
     * @param startIndex 当前页第一条在全量列表中的下标，用于生成连续序号
     */
    public void setData(List<TNFCPatrolPosition> list, Map<String, PositionForm> formMap, int startIndex) {
        this.list = (list == null) ? new ArrayList<>() : list;
        this.formMap = (formMap == null) ? new HashMap<>() : formMap;
        this.startIndex = Math.max(0, startIndex);
        notifyDataSetChanged();
    }

    /**
     * 某个位号的录入数据变化后，只刷新这一行。
     */
    public void notifyFormChanged(TNFCPatrolPosition position) {
        int index = list.indexOf(position);
        if (index >= 0) {
            notifyItemChanged(index);
        }
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_patrol_position, parent, false);

        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        TNFCPatrolPosition item = list.get(position);

        // 序号：跨页连续，第 2 页从 startIndex+1 接着排
        holder.tvIndex.setText(String.valueOf(startIndex + position + 1));

        // 位号
        holder.tvPos.setText(TextUtils.isEmpty(item.getPos())
                ? holder.itemView.getContext().getString(R.string.insp_pos_name_placeholder)
                : item.getPos());

        // 位号名称（后端未部署时该字段为空，用占位符兜底）
        holder.tvPosName.setText(TextUtils.isEmpty(item.getPos_name())
                ? holder.itemView.getContext().getString(R.string.insp_pos_name_placeholder)
                : item.getPos_name());

        // 填写状态
        boolean filled = formMap.containsKey(item.getId());
        if (filled) {
            holder.tvState.setText(R.string.insp_filled);
            holder.tvState.setBackgroundResource(R.drawable.bg_status_normal);
            holder.tvState.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.insp_green_800));
        } else {
            holder.tvState.setText(R.string.insp_unfilled);
            holder.tvState.setBackgroundResource(R.drawable.bg_status_idle);
            holder.tvState.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.insp_text_tertiary));
        }

        holder.itemView.setOnClickListener(v -> {
            int index = holder.getBindingAdapterPosition();
            if (listener == null || index == RecyclerView.NO_POSITION) {
                return;
            }

            listener.onItemClicked(list.get(index));
        });
    }

    @Override
    public int getItemCount() {
        return list == null ? 0 : list.size();
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvIndex;
        TextView tvPos;
        TextView tvPosName;
        TextView tvState;

        ViewHolder(@NonNull View v) {
            super(v);

            tvIndex = v.findViewById(R.id.tvIndex);
            tvPos = v.findViewById(R.id.tvPos);
            tvPosName = v.findViewById(R.id.tvPosName);
            tvState = v.findViewById(R.id.tvState);
        }
    }

    public interface OnItemClickListener {
        void onItemClicked(TNFCPatrolPosition position);
    }

    public void setOnItemClickListener(OnItemClickListener listener) {
        this.listener = listener;
    }
}

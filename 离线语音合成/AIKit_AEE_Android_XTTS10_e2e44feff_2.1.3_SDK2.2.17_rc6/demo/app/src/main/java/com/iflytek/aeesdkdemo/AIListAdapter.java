package com.iflytek.aeesdkdemo;

import android.annotation.SuppressLint;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.iflytek.aeesdkdemo.model.AIInfo;
import com.iflytek.aeesdkdemo.model.AIType;

import java.util.ArrayList;
import java.util.List;

public class AIListAdapter extends RecyclerView.Adapter {

    private List<AIInfo> mAIInfos;

    private OnItemClickListener listener;

    public AIListAdapter() {
        mAIInfos = new ArrayList<>();
        mAIInfos.add(new AIInfo(AIType.SDK_INIT,"SDK初始化"));
        mAIInfos.add(new AIInfo(AIType.XTTS10,"离线合成1.0"));
    }

    public void setListener(OnItemClickListener listener) {
        this.listener = listener;
    }

    @NonNull
    @org.jetbrains.annotations.NotNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull @org.jetbrains.annotations.NotNull ViewGroup parent, int viewType) {
        View itemView = LayoutInflater.from(parent.getContext()).inflate(R.layout.ai_list_item, parent, false);
        MyHolder viewHolder = new MyHolder(itemView);
        return viewHolder;
    }

    @Override
    public void onBindViewHolder(@NonNull @org.jetbrains.annotations.NotNull RecyclerView.ViewHolder holder, @SuppressLint("RecyclerView") int position) {
        ((MyHolder)holder).name.setText(mAIInfos.get(position).AINmae);
        ((MyHolder)holder).name.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null){
                    listener.onItemClicked(mAIInfos.get(position).type);
                }
            }
        });
    }

    @Override
    public int getItemCount() {
        return mAIInfos.size();
    }

    class MyHolder extends RecyclerView.ViewHolder
    {
        public TextView name;

        public MyHolder(@NonNull View itemView)
        {
            super(itemView);
            this.name = itemView.findViewById(R.id.textView);
        }

    }

    public interface OnItemClickListener{
        void onItemClicked(AIType aiType);
    }

}

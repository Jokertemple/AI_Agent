package com.iflytek.aeesdkdemo.esr.fragment;

import android.os.Bundle;
import android.os.Handler;
import android.os.Message;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.iflytek.aeesdkdemo.R;
import com.iflytek.aeesdkdemo.esr.listener.RecordListener;

import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.atomic.AtomicBoolean;

public class RecordFragment extends Fragment {

    private View contentView;
    private TextView tvRecord, tvTime;
    private RecordListener recordListener;
    private AtomicBoolean isStart = new AtomicBoolean(false);
    private final static int COUNT_TIME = 1024;

    public void setRecordListener(RecordListener recordListener) {
        this.recordListener = recordListener;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        contentView = LayoutInflater.from(getContext()).inflate(R.layout.fragment_record_cnenesr, container, false);
        initView();
        return contentView;
    }

    private void initView() {
        tvRecord = contentView.findViewById(R.id.tv_record);
        tvTime = contentView.findViewById(R.id.tv_time);

        tvRecord.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (recordListener != null) {
                    if (isStart.get()) {
                        recordListener.end();
                    } else {
                        recordListener.start();

                    }
                }
            }
        });
    }

    public void startRecord() {
        tvRecord.post(new Runnable() {
            @Override
            public void run() {
                isStart.set(true);
                tvRecord.setText("停止执行");
                countDownTime();
            }
        });


    }

    public void stopRecord() {
        tvRecord.post(new Runnable() {
            @Override
            public void run() {
                isStart.set(false);
                tvRecord.setText("开始执行");

                if (timerTask != null) {
                    timerTask.cancel();
                }
                totalTime = 0;
                setTimeView();
            }
        });


    }

    private void countDownTime() {

        if (timer != null) {
            timer.cancel();
            timer = null;
        }
        if (timerTask != null) {
            timerTask.cancel();
            timerTask = null;
        }
        timerTask = new TimerTask() {
            @Override
            public void run() {
                Message message = Message.obtain();
                message.what = COUNT_TIME;
                mHandle.sendMessage(message);
                totalTime++;
            }
        };
        timer = new Timer();
        timer.schedule(timerTask, 0, 1000);

    }

    private Handler mHandle = new Handler() {
        @Override
        public void handleMessage(@NonNull Message msg) {
            switch (msg.what) {
                case COUNT_TIME:
                    setTimeView();

                    break;
                default:
                    break;
            }
        }
    };
    private long totalTime = 0;
    private TimerTask timerTask;
    private Timer timer;

    private void setTimeView() {

        int second = (int) (totalTime % 60);
        int minuter = (int) (totalTime / 60);
        int hour = (int) (totalTime / 3600);
        StringBuilder builder = new StringBuilder();
        if (hour < 10) {
            builder.append("0");
        }
        builder.append(hour).append(":");
        if (minuter < 10) {
            builder.append("0");
        }
        builder.append(minuter).append(":");
        if (second < 10) {
            builder.append("0");
        }
        builder.append(second);
        tvTime.setText(builder.toString());
    }
}

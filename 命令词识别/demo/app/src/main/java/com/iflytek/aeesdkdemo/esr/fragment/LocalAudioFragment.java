package com.iflytek.aeesdkdemo.esr.fragment;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.iflytek.aeesdkdemo.R;
import com.iflytek.aeesdkdemo.esr.listener.CodingListener;
import com.iflytek.aeesdkdemo.esr.utils.GetFilePathFromUri;

public class LocalAudioFragment extends Fragment {
    private View contentView;
    private CodingListener codingListener;
    private int currentTypeId = 0;
    private TextView tvPath,tvLoadAudio,tvStart;
    private static final int AUDIO_FILE_SELECT_CODE = 1024;
    public void setCodingListener(CodingListener codingListener) {
        this.codingListener = codingListener;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        contentView = LayoutInflater.from(getContext()).inflate(R.layout.fragment_local_cnenesr,container,false);
        initView();
        return contentView;
    }

    private void initView(){
        tvPath = contentView.findViewById(R.id.tv_path);
        tvLoadAudio = contentView.findViewById(R.id.tv_load_audio);
        tvStart = contentView.findViewById(R.id.tv_start);
        initClickListener();
    }
    private void initClickListener(){
        tvLoadAudio.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                showFileChooser();
            }
        });
        tvStart.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
               new Thread(new Runnable() {
                   @Override
                   public void run() {
                       start();
                   }
               }).start();
            }
        });

    }

    private String outFilePath = "";
    private String filePath = "";

    public void setFilePath(String filePath) {
        this.filePath = filePath;
    }

    private void start(){
        if (currentTypeId == 0){
            filePath = tvPath.getText().toString();
        }
        if (filePath.isEmpty()){
            if (codingListener != null){
                codingListener.codingMsg("请选择需要传入的音频路径");
                return;
            }
        }
        if (codingListener != null){
            codingListener.start(filePath);
        }
    }


    public void setAudioPathTv(String text){
        tvPath.setText(text);
    }

    private void showFileChooser() {
        //调用系统文件管理器
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        //设置文件格式
        intent.setType("*/*");
        startActivityForResult(intent,AUDIO_FILE_SELECT_CODE);

    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        switch (requestCode) {
            case AUDIO_FILE_SELECT_CODE:
                if(data!=null){
                    Uri uri = data.getData();
                    String path = GetFilePathFromUri.getFileAbsolutePath(getContext(),uri);
                    setFilePath(path);
                    outFilePath = path;
                    tvPath.setText(path);
                }
                break;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }


}

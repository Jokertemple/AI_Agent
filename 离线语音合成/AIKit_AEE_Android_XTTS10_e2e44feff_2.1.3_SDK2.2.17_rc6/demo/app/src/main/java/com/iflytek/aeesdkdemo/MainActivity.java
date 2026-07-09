package com.iflytek.aeesdkdemo;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.widget.TextView;
import android.widget.Toast;

import com.hjq.permissions.OnPermission;
import com.hjq.permissions.XXPermissions;
import com.iflytek.aeesdkdemo.model.AIType;
import com.iflytek.aeesdkdemo.xtts.XTTSActivity;
import com.iflytek.aikit.core.AiHelper;
import com.iflytek.aikit.core.BaseLibrary;
import com.iflytek.aikit.core.CoreListener;
import com.iflytek.aikit.core.ErrType;
import com.iflytek.aikit.core.LogLvl;

import java.util.List;

public class MainActivity extends AppCompatActivity implements AIListAdapter.OnItemClickListener {
    private final String TAG = "AEELog";
    RecyclerView mRecyclerView;
    private AIListAdapter aiListAdapter;
    private String APPID;
    private String APIKEY;
    private String APISECRET;
    private String WORK_DIR;
    private int authResult = -1;
    private TextView mTv_authResult;
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        mRecyclerView = findViewById(R.id.recyclerview);
        mRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        mTv_authResult = findViewById(R.id.auth);
        aiListAdapter = new AIListAdapter();
        aiListAdapter.setListener(this);
        mRecyclerView.setAdapter(aiListAdapter);
        initInfo();
    }


    private void getPermission(){
        /**
         * 获取相关权限。
         * 本地存储的读写权限:用于SDK从workdir中读取资源文件或者测试音频，日志存放到workdir以及引擎运行结果的保存目录
         * 网络权限:首次运行鉴权时需要联网拉去协议，鉴权成功后，可在无网环境下运行，此时则可以不需要网络权限
         * 录音权限:Demo需要从麦克风获取录音数据用于演示识别，唤醒，命令词等能力
         */
        XXPermissions.with(this).permission("android.permission.WRITE_EXTERNAL_STORAGE"
                , "android.permission.READ_EXTERNAL_STORAGE"
                , "android.permission.INTERNET"
                , "android.permission.MANAGE_EXTERNAL_STORAGE").request(new OnPermission() {
            @Override
            public void hasPermission(List<String> granted, boolean all) {
                Log.d(TAG,"SDK获取系统权限成功:"+all);
                for(int i=0;i<granted.size();i++){
                    Log.d(TAG,"获取到的权限有："+granted.get(i));
                }
                if(all){
                    initSDK();
                }
            }

            @Override
            public void noPermission(List<String> denied, boolean quick) {
                if(quick){
                    Log.e(TAG,"onDenied:被永久拒绝授权，请手动授予权限");
                    XXPermissions.startPermissionActivity(MainActivity.this,denied);
                }else{
                    Log.e(TAG,"onDenied:权限获取失败");
                }
            }
        });
    }


    private void initInfo() {
        APPID = getResources().getString(R.string.appId);
        APIKEY = getResources().getString(R.string.apiKey);
        APISECRET = getResources().getString(R.string.apiSecret);
        WORK_DIR = getResources().getString(R.string.workDir);
    }
    //授权结果回调
    private CoreListener coreListener = new CoreListener() {
        @Override
        public void onAuthStateChange(final ErrType type, final int code) {
            Log.i(TAG, "core listener code:" + code);

            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    switch (type) {
                        case AUTH:
                            authResult = code;
                            if(code == 0){
                                mTv_authResult.setText("SDK授权成功");
                            }else{
                                mTv_authResult.setText("SDK授权失败，授权码为:"+authResult);
                            }
                            break;
                        case HTTP:
                            Toast.makeText(MainActivity.this, "SDK状态：HTTP认证结果" + code,
                                    Toast.LENGTH_SHORT).show();
                            break;
                        default:
                            Toast.makeText(MainActivity.this, "SDK状态：其他错误" + code,
                                    Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }
    };

    private void initSDK(){
        AiHelper.getInst().setLogInfo(LogLvl.VERBOSE, 1, "/sdcard/iflytek/aikit/aeeLog.txt");
        //设定初始化参数
        BaseLibrary.Params params = BaseLibrary.Params.builder()
                .appId(APPID)  //您的应用ID，可从控制台查看
                .apiKey(APIKEY) //您的APIKEY，可从控制台查看
                .apiSecret(APISECRET) //您的APISECRET，可从控制台查看
                .workDir(WORK_DIR) //SDK的工作目录，需要确保有读写权限。一般用于存放离线能力资源，日志存放目录等使用。
                .build();
        //初始化SDK
        new Thread(new Runnable() {
            @Override
            public void run() {
                AiHelper.getInst().initEntry(MainActivity.this.getApplicationContext(),params);
            }
        }).start();
        AiHelper.getInst().registerListener(coreListener);// 注册SDK 初始化状态监听
    }



    @Override
    public void onItemClicked(AIType aiType) {
        if (aiType == AIType.SDK_INIT){
            getPermission();
            return;
        }
        if(authResult!=0){
            mTv_authResult.setText("请先初始化SDK");
            return;
        }
        switch (aiType) {
            case XTTS10:
                jump(XTTSActivity.class);
                break;
            default:
                break;
        }
    }

    private void jump(Class jumpAct) {
        try {
            Intent intent = new Intent(this, jumpAct);
            startActivity(intent);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        //逆初始化
        AiHelper.getInst().unInit();
    }
}
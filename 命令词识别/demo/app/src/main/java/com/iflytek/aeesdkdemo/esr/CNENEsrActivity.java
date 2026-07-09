package com.iflytek.aeesdkdemo.esr;

import android.content.Intent;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.util.Log;
import android.view.View;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.NestedScrollView;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentPagerAdapter;

import com.google.android.material.tabs.TabLayout;
import com.hjq.permissions.OnPermission;
import com.hjq.permissions.XXPermissions;
import com.iflytek.aeesdkdemo.esr.fragment.LocalAudioFragment;
import com.iflytek.aeesdkdemo.esr.fragment.RecordFragment;
import com.iflytek.aeesdkdemo.esr.listener.CodingListener;
import com.iflytek.aeesdkdemo.esr.listener.RecordListener;
import com.iflytek.aeesdkdemo.esr.utils.GetFilePathFromUri;
import com.iflytek.aeesdkdemo.utils.FileUtils;

import java.io.UnsupportedEncodingException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import com.iflytek.aeesdkdemo.R;
import com.iflytek.aikit.core.AiAudio;
import com.iflytek.aikit.core.AiHandle;
import com.iflytek.aikit.core.AiHelper;
import com.iflytek.aikit.core.AiListener;
import com.iflytek.aikit.core.AiRequest;
import com.iflytek.aikit.core.AiResponse;
import com.iflytek.aikit.core.AiStatus;


/**
 * 离线中英命令词 e75f07b62
 * 调用流程：SDKinit-registerListener-start-write-read-end-engineUninit-SDKUninit
 */
public class CNENEsrActivity extends AppCompatActivity {

    private final String TAG = "AEELog";
    private static final String ABILITYID = "e75f07b62";

    private AtomicBoolean isEnd = new AtomicBoolean(true);
    private AtomicBoolean isStartRecord = new AtomicBoolean(false);
    private static final int AUDIO_FILE_SELECT_CODE = 1024;
    private TabLayout mTabLayout;
    private MyViewPager mVpLayout;
    private TextView tv_notification, tv_db,tv_fsa,tv_load_fsa;
    private RadioGroup rg_languageType;
    private LocalAudioFragment mLocalFragment;
    private RecordFragment mRecordFragment;
    private NestedScrollView mNesScroll;
    private String audioPath,fsaPath;
    private AudioRecord audioRecord = null;
    //录音缓冲区大小
    private final int BUFFER_SIZE = 1280;
    //录音是否在进行
    private AtomicBoolean isRecording = new AtomicBoolean(false);
    private boolean isLoadData = false;
    private AiHandle aiHandle;
    private int languageType = 0;

    private static final int START = 0x0001;
    private static final int WRITE_BY_RECORDING = 0x0002;
    private static final int WRITE_BY_READFILE = 0x0003;
    private static final int END = 0x0004;
    private boolean engineInit = false;
    private Handler mHandler;
    int index = 0;


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cnenesr);
        initView();
        AiHelper.getInst().registerListener(ABILITYID, edListener);
        initEngine();
        mThread.start();
    }
    /**↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓SDK处理逻辑↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓**/
    private Thread mThread = new Thread(new Runnable() {
        @Override
        public void run() {
            Looper.prepare();
            mHandler = new Handler(Looper.myLooper()){

                @Override
                public void handleMessage(@NonNull Message msg) {
                    super.handleMessage(msg);
                    switch(msg.what){
                        case START:
                            /**
                             * 开始会话
                             */
                            Log.d(TAG,"START");
                            int ret = start();
                            if(ret == 0){
                                int type = msg.arg1;
                                if(type == WRITE_BY_RECORDING){
                                    createAudioRecord();//创建录音器
                                    isRecording.set(true);
                                    mRecordFragment.startRecord();
                                    audioRecord.startRecording();//录音器启动录音
                                }
                                mHandler.removeCallbacksAndMessages(null);//清空消息队列
                                Message write_msg = new Message();
                                write_msg.what = type;
                                write_msg.obj = AiStatus.BEGIN;
                                mHandler.sendMessage(write_msg);//调用write方法送音频数据给引擎
                            }
                            break;
                        case WRITE_BY_RECORDING:
                            /**
                             * 写入数据-录音方式
                             */
                            AiStatus status =(AiStatus)msg.obj;
                            byte data[] = new byte[BUFFER_SIZE];
                            int read = audioRecord.read(data, 0, BUFFER_SIZE);
                            //平方和除以数据总长度，得到音量大小。
                            final int volume = calculateVolume(data);
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    tv_db.setText("当前分贝:" + Math.abs(volume));
                                }
                            });
                            if (AudioRecord.ERROR_INVALID_OPERATION != read) {
                                //处理录音数据
                                write(data, status);//送尾帧
                            }
                            if(AiStatus.END == status){
                                if (mRecordFragment != null&&audioRecord != null) {
                                    mRecordFragment.stopRecord();
                                    audioRecord.stop();
                                    isRecording.set(false);
                                    tv_db.postDelayed(new Runnable() {
                                        @Override
                                        public void run() {
                                            tv_db.setText("当前分贝: ");
                                        }
                                    }, 200);
                                }
                            }else{
                                if(isRecording.get()){
                                    Message write_msg = new Message();
                                    write_msg.what = WRITE_BY_RECORDING;
                                    write_msg.obj = AiStatus.CONTINUE;
                                    mHandler.sendMessage(write_msg);//调用write方法送音频数据给引擎
                                }
                            }
                            break;
                        case WRITE_BY_READFILE:
                            /**
                             * 写入数据-读文件方式
                             */
                            Log.d(TAG,"LOCAL");
                            try {
                                byte[] audioData = FileUtils.readStream(audioPath);
                                int leftAudioBytes = audioData.length;
                                int byteWrites = 320;
                                int writeLen = 0;
                                int index = 0;

                                while (leftAudioBytes > 0) {
                                    if (leftAudioBytes > byteWrites) {
                                        writeLen = byteWrites;
                                    } else {
                                        writeLen = leftAudioBytes;
                                    }
                                    leftAudioBytes -= writeLen;

                                    byte[] part = Arrays.copyOfRange(audioData, index * byteWrites,
                                            index * byteWrites + writeLen);
                                    if (index == 0) {
                                        status = AiStatus.BEGIN;
                                    } else if (leftAudioBytes == 0) {
                                        status = AiStatus.END;
                                    } else {
                                        status = AiStatus.CONTINUE;
                                    }
                                    write(part,status);
                                    index++;
                                }
                            } catch (Exception e) {
                                e.printStackTrace();
                            }
                            break;
                        case END:
                            /**
                             * 结束会话
                             */
                            Log.d(TAG,"END");
                            end();
                            break;
                    }
                }
            };
            Looper.loop();
        }
    });

    /**
     * 能力监听回调
     */
    private AiListener edListener = new AiListener() {
        @Override
        public void onResult(int handleID, List<AiResponse> outputData, Object usrContext) {
            if (null != outputData && outputData.size() > 0) {
                Log.i(TAG, "onResult:handleID:" + handleID + ":" + outputData.size() + "," +
                        "usrContext:" + usrContext);
                for (int i = 0; i < outputData.size(); i++) {
                    Log.d(TAG,"onResult:handleID:" + handleID + ":" + outputData.get(i).getKey()+" status："+outputData.get(i).getStatus());
                    String result = null;
                    /**
                     * key的取值以及含义
                     * pgs:progressive格式的结果，即可以实时刷屏
                     * htk:带有分词信息的结果，每一个分词结果占一行
                     * plain:类比于htk，把一句话结果中的所有分词拼成完整一句，若有后处理，则也含有后处理的结果信息，plain是每一段话的最终结果
                     * vad:语音端点检测结果(需要打开vad功能才会返回)bg:前端点，ed:后端点。单位:帧(10ms)
                     * readable:json格式的结果。
                     */
                    String key   = outputData.get(i).getKey();   //引擎结果的key
                    byte[] bytes = outputData.get(i).getValue(); //识别结果
                    try {
                        result = new String(bytes, "GBK");
                    } catch (UnsupportedEncodingException e) {
                        e.printStackTrace();
                    }
                    Log.d(TAG, key + "： " + result);

                    if (key.contains("pgs")) {
                        showInfo(key + ": \n " + result);
                    }else if(key.contains("plain")){
                        showInfo(key + ": \n " + result);
                    }
                }

                if (outputData.size() > 0 && outputData.get(0).getStatus() == 2) {
                    if (aiHandle != null) {
                        mHandler.sendEmptyMessage(END);
                    }
                    if (mRecordFragment != null&&audioRecord != null) {
                        mRecordFragment.stopRecord();
                        audioRecord.stop();
                        isRecording.set(false);
                        tv_db.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                tv_db.setText("当前分贝: ");
                            }
                        }, 200);
                    }
                }
            }
        }

        @Override
        public void onEvent(int i, int i1, List<AiResponse> list, Object o) {
            Log.i(TAG, "onEvent:" + i + ",event:" + i1);

        }

        @Override
        public void onError(int i, int i1, String s, Object o) {
            showInfo("错误通知，能力执行终止,Ability " + i + " ERROR::" + s + ",err code:" + i1);
        }
    };
    /**
     * 创建录音器
     */
    private void createAudioRecord() {
        if (isRecording.get()) {
            return;
        }
        if (audioRecord == null) {
            Log.d(TAG,"createAudioRecord");
            audioRecord = new AudioRecord(MediaRecorder.AudioSource.MIC,
                    16000,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    BUFFER_SIZE);
        }
    }
    /**
     * 开始会话
     */
    private int start(){
        unLoadData();
        if (!isLoadData) {//加载个性化资源至缓存。个性化资源如果没有变动的话，仅需加载一次，不用每次start都去加载。如果变动了则需要先卸载(调用unLoadData)，再重新加载
            /*****
             * FSA:fsa命令词文件
             */
            fsaPath = tv_fsa.getText().toString();
            AiRequest.Builder customBuilder = AiRequest.builder();
            customBuilder.customText("FSA", fsaPath, index);
            int ret = AiHelper.getInst().loadData(ABILITYID, customBuilder.build());
            if (ret != 0) {
                showInfo("open esr loadData 失败：" + ret);
                return ret;
            }
            isLoadData = true;
        }
        int ret = 0;
        int[] indexs = {index};
        ret = AiHelper.getInst().specifyDataSet(ABILITYID, "FSA", indexs);//从缓存中把个性化资源设置到引擎中
        if (ret != 0) {
            showInfo("open esr specifyDataSet 失败：" + ret);
            return ret;
        }
        showInfo("open esr specifyDataSet  success：" + ret);
        AiRequest.Builder paramBuilder = AiRequest.builder();
        paramBuilder.param("languageType", languageType);//0:中文, 1:英文
        paramBuilder.param("vadEndGap", 60);//子句分割时间间隔，中文建议60，英文建议75
        paramBuilder.param("vadOn", true);//vad开关
        paramBuilder.param("beamThreshold", 20);//解码控制beam的阈值，中文建议20，英文建议25
        paramBuilder.param("hisGramThreshold", 3000);//解码Gram阈值，建议值3000
        paramBuilder.param("vadLinkOn", false);//vad子句连接开关
        paramBuilder.param("vadSpeechEnd", 80);//vad后端点
        paramBuilder.param("vadResponsetime", 1000);//vad前端点
        paramBuilder.param("postprocOn", false);//后处理开关
        paramBuilder.param("vadEnergyThreshold", 9);//vad前端点
        paramBuilder.param("vadThreshold", 0.1332);//后处理开关
        isEnd.set(false);
        aiHandle = AiHelper.getInst().start(ABILITYID, paramBuilder.build(), null);
        if (aiHandle.getCode() != 0) {
            showInfo("open esr start失败：" + aiHandle.getCode());
            return aiHandle.getCode();
        }
        return 0;
    }
    /**
     * 写入数据
     */
    private  void write(byte[] part, AiStatus status) {
        if (isEnd.get()) {
            return;
        }
        AiRequest.Builder dataBuilder = AiRequest.builder();
        int ret = 0;
        /**
         * 送入音频需要标识音频的状态，第一帧为起始帧，status要传AiStatus.BEGIN,最后一帧为结束帧，status要传AiStatus.END,其他为中间帧，status要传AiStatus.CONTINUE
         * 音频要求16bit，16K，单声道的pcm音频。
         * 建议每次发送音频间隔40ms，每次发送音频字节数为一帧音频大小的整数倍。
         */
        AiAudio aiAudio = AiAudio.get("audio").data(part).status(status).valid();
        dataBuilder.payload(aiAudio);

        ret = AiHelper.getInst().write(dataBuilder.build(), aiHandle);
        if (ret == 0) {
            ret = AiHelper.getInst().read(ABILITYID, aiHandle);
            if (ret != 0) {
                showInfo("read失败：" + ret + " ");
            }
        } else {
            showInfo("write失败：" + ret + " ");
        }
    }
    /**
     * 结束会话
     */
    private void end() {
        if (!isEnd.get()) {
            int ret = AiHelper.getInst().end(aiHandle);
            if (ret == 0) {
                isEnd.set(true);
                aiHandle = null;
                showInfo("识别完成，end： " + ret);
            } else {
                isEnd.set(false);
                showInfo("识别失败，end： " + ret);
            }
        }
    }
    /**
     * 卸载资源
     */
    private void unLoadData() {
        int ret = 0;
        if (isLoadData) {
            ret = AiHelper.getInst().unLoadData(ABILITYID, "FSA", index);
            if (ret != 0) {
                showInfo("esr unloadData  失败");
            } else {
                showInfo("esr unloadData  成功");
                isLoadData = false;
            }
        }
    }
    /**
     * 引擎初始化
     */
    private void initEngine() {
        int ret = 0;
        if (!engineInit) {
            AiRequest.Builder engineBuilder = AiRequest.builder();
            engineBuilder.param("decNetType", "fsa");
            engineBuilder.param("punishCoefficient", 0.0);
            engineBuilder.param("wfst_addType", languageType); // 0中文，1英文
            ret = AiHelper.getInst().engineInit(ABILITYID, engineBuilder.build());
            if (ret != 0) {
                showInfo("engineInit 失败!" + ret);
                return;
            }
            showInfo("ESR engineInit  成功：" + ret);
            engineInit = true;
        }


    }
/**↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑SDK处理逻辑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑**/
/**↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓Demo界面相关逻辑↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓**/
    /**
     * 初始化控件
     */
    private void initView() {
        tv_notification = findViewById(R.id.cee_tv_content);
        tv_db = findViewById(R.id.cee_tv_db);
        tv_fsa = findViewById(R.id.cee_tv_fsapath);
        tv_load_fsa = findViewById(R.id.cee_tv_load_fsa);
        mTabLayout = findViewById(R.id.cee_tl_layout);
        mVpLayout = findViewById(R.id.cee_vp_pager);
        mNesScroll = findViewById(R.id.cee_nsv_scroll);
        rg_languageType = findViewById(R.id.cee_rb_languageType);
        rg_languageType.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(RadioGroup group, int checkedId) {
                switch (checkedId){
                    case R.id.cee_rb_cn:
                        languageType = 0;
                        break;
                    case R.id.cee_rb_en:
                        languageType = 1;
                        break;
                }
                if(engineInit){
                    unLoadData();
                    AiHelper.getInst().engineUnInit(ABILITYID);
                    engineInit = false;
                    initEngine();
                }
                audioPath = null;
                fsaPath = null;
                tv_fsa.setText("");
                if(mLocalFragment!=null){
                    mLocalFragment.setAudioPathTv("");
                }

            }
        });
        tv_load_fsa.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                showFileChooser();
            }
        });
        initTab();
    }
    /**
     * 初始化Tab
     */
    private void initTab() {
        initFragment();
        MyAdapter myAdapter = new MyAdapter(this.getSupportFragmentManager());
        myAdapter.setFragments(fragments);
        myAdapter.notifyDataSetChanged();
        mTabLayout.setupWithViewPager(mVpLayout);
        mVpLayout.setAdapter(myAdapter);

    }
    /**
     * 调用资源管理器
     */
    private void showFileChooser() {
        //调用系统文件管理器
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        //设置文件格式
        intent.setType("*/*");
        startActivityForResult(intent, AUDIO_FILE_SELECT_CODE);
    }
    private void getPermission(){
        /**
         * 获取录音权限。
         * 录音权限:Demo需要从麦克风获取录音数据用于演示唤醒，命令词等能力
         */
        XXPermissions.with(this).permission("android.permission.RECORD_AUDIO").request(new OnPermission() {
            @Override
            public void hasPermission(List<String> granted, boolean all) {
                Log.d(TAG,"SDK获取系统权限成功:"+all);
                for(int i=0;i<granted.size();i++){
                    Log.d(TAG,"获取到的权限有："+granted.get(i));
                }
                if(all){
                    isStartRecord.set(false);
                    Message msg = new Message();
                    msg.what = START;
                    msg.arg1 = WRITE_BY_RECORDING;
                    mHandler.sendMessage(msg);
                }
            }

            @Override
            public void noPermission(List<String> denied, boolean quick) {
                if(quick){
                    Log.e(TAG,"onDenied:被永久拒绝授权，请手动授予权限");
                    showInfo("SDK获取录音权限失败，请手动赋予录音权限。");
                    XXPermissions.startPermissionActivity(CNENEsrActivity.this,denied);
                }else{
                    showInfo("SDK获取录音权限失败，请手动赋予录音权限。");
                    Log.e(TAG,"onDenied:权限获取失败");
                }
            }
        });
    }
    private List<Fragment> fragments = new ArrayList<>();
    /**
     * 初始化FragMent
     */
    private void initFragment() {
        mLocalFragment = new LocalAudioFragment();
        mLocalFragment.setCodingListener(new CodingListener() {

            @Override
            public void codingMsg(String msg) {
                showInfo(msg);
            }

            @Override
            public void start(final String path) {//通过读文件的方式进行识别
                if (!isEnd.get()) {
                    showInfo("等待结果中,请稍等.");
                    return;
                }
                audioPath = path;
                Message msg = new Message();
                msg.what = START;
                msg.arg1 = WRITE_BY_READFILE;
                mHandler.sendMessage(msg);
            }
        });
        mRecordFragment = new RecordFragment();
        mRecordFragment.setRecordListener(new RecordListener() {//通过录音的方式进行识别
            @Override
            public void start() {//启动识别
                getPermission();
            }

            @Override
            public void end() {//停止识别，写尾帧
                Log.e(TAG, "stop_1");
                Message msg = new Message();
                msg.what = WRITE_BY_RECORDING;
                msg.obj = AiStatus.END;
                mHandler.sendMessage(msg);
            }
        });
        fragments.clear();
        fragments.add(mLocalFragment);
        fragments.add(mRecordFragment);
    }
    /**
     * 根据录音数据计算音量
     */
    private int calculateVolume(byte[] buffer) {
        double sumVolume = 0.0;
        double avgVolume = 0.0;
        int volume = 0;
        for (int i = 0; i < buffer.length; i += 2) {
            int v1 = buffer[i] & 0xFF;
            int v2 = buffer[i + 1] & 0xFF;
            int temp = v1 + (v2 << 8);// 小端
            if (temp >= 0x8000) {
                temp = 0xffff - temp;
            }
            sumVolume += Math.abs(temp);
        }
        avgVolume = sumVolume / buffer.length / 2;
        volume = (int) (Math.log10(1 + avgVolume) * 10);
        return volume;
    }
    /**
     * 显示信息到界面
     */
    private void showInfo(final String info) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                tv_notification.post(new Runnable() {
                    @Override
                    public void run() {
                        tv_notification.append("\r\n");
                        tv_notification.append(info);
                        mNesScroll.post(new Runnable() {
                            @Override
                            public void run() {
                                mNesScroll.fullScroll(View.FOCUS_DOWN);
                            }
                        });
                    }
                });
            }
        });
    }
    public static final String[] titles = {"上传音频", "录音"};

    public static class MyAdapter extends FragmentPagerAdapter {
        private List<Fragment> fragments = new ArrayList<>();

        public void setFragments(List<Fragment> fragments) {
            this.fragments.clear();
            this.fragments.addAll(fragments);
        }

        public MyAdapter(@NonNull FragmentManager fm) {
            super(fm);
        }

        @NonNull
        @Override
        public Fragment getItem(int position) {
            return fragments.get(position);
        }


        @Override
        public int getCount() {
            return fragments.size();
        }

        @Nullable
        @Override
        public CharSequence getPageTitle(int position) {
            return titles[position];
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        switch (requestCode) {
            case AUDIO_FILE_SELECT_CODE:
                if (data != null) {
                    Uri uri = data.getData();
                    String path = GetFilePathFromUri.getFileAbsolutePath(this, uri);
                    fsaPath = path;
                    tv_fsa.setText(fsaPath);
                }
                break;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }
    /**↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑Demo界面相关逻辑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑**/
    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (mRecordFragment != null&&audioRecord != null) {
            mRecordFragment.stopRecord();
            audioRecord.stop();
            isRecording.set(false);
        }
        end();
        unLoadData();
        AiHelper.getInst().engineUnInit(ABILITYID);
        audioRecord = null;
    }
}
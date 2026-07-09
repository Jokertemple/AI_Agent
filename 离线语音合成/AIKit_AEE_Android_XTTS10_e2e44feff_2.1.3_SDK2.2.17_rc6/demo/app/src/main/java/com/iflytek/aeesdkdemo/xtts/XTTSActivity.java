package com.iflytek.aeesdkdemo.xtts;

import android.app.ProgressDialog;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.util.Log;
import android.view.View;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.iflytek.aeesdkdemo.R;
import com.iflytek.aeesdkdemo.ThisApp;
import com.iflytek.aeesdkdemo.adapter.SpinnerAdapter;
import com.iflytek.aeesdkdemo.model.ParamInfo;
import com.iflytek.aeesdkdemo.model.ErrorCode;
import com.iflytek.aeesdkdemo.utils.AudioTrackManager;
import com.iflytek.aeesdkdemo.utils.FileUtils;
import com.iflytek.aeesdkdemo.utils.NumberUtils;
import com.iflytek.aikit.core.AeeEvent;

import com.iflytek.aikit.core.AiHandle;
import com.iflytek.aikit.core.AiHelper;
import com.iflytek.aikit.core.AiInput;
import com.iflytek.aikit.core.AiListener;
import com.iflytek.aikit.core.AiRequest;
import com.iflytek.aikit.core.AiResponse;
import com.iflytek.aikit.core.AiText;


import java.io.File;
import java.io.FileOutputStream;
import java.io.UnsupportedEncodingException;
import java.util.List;

/**
 * 离线语音合成XTTS10 e2e44feff
 * 调用流程：SDKinit-registerListener-start-write-end-engineUninit-SDKUninit
 */
public class XTTSActivity extends AppCompatActivity implements SeekBar.OnSeekBarChangeListener,
        AdapterView.OnItemSelectedListener {
    private final String TAG = "AEELog";
    private String ABILITYID = "e2e44feff";

    Spinner sp_vcn, sp_language;
    Button btn_start;
    EditText ed_input;
    XTTSParams xttsParams = new XTTSParams();
    SeekBar sb_pitch, sb_speed, sb_volume;
    TextView tv_pitch_txt, tv_speed_txt, tv_volume_txt,tv_err_info;
    //测试环境
    private AiHandle aiHandle;


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_xtts);
        AiHelper.getInst().registerListener(ABILITYID, aiRespListener);// 注册能力结果监听
        initView();
        mAudioPlayThread.start();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stop();
        //逆初始化
        AiHelper.getInst().engineUnInit(ABILITYID);
    }

    /**↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓SDK处理逻辑↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓**/
    /**
     * 结果监听回调
     */
    private AiListener aiRespListener = new AiListener(){

        @Override
        public void onResult(int handleID, List<AiResponse> list, Object usrContext) {
            if (null != list && list.size() > 0) {
                for (int i = 0; i < list.size(); i++) {
                    byte[] bytes = list.get(i).getValue();
                    if (bytes == null) {
                        continue;
                    }

                    Log.d(TAG,"onResult:handleID:" + handleID + ":" + list.get(i).getKey());
                    String key = list.get(i).getKey();
                    if("audio".equals(key)){
                        FileUtils.writeFile(getResources().getString(R.string.workDir)+ File.separator + "output.pcm", bytes);
                        Bundle bundle = new Bundle();
                        bundle.putByteArray("audio", bytes);
                        Message msg = mAudioPlayHandler.obtainMessage();
                        msg.what = AUDIOPLAYER_WRITE;
                        msg.obj = bundle;
                        mAudioPlayHandler.sendMessage(msg);
                    }
                }
            }
        }

        @Override
        public void onEvent(int handleID, int event, List<AiResponse> eventData, Object usrContext) {
            if (event == AeeEvent.AEE_EVENT_END.getValue()) {  // 引擎计算开始事件
                AiHelper.getInst().end(aiHandle);
                mAudioPlayHandler.sendEmptyMessage(AUDIOPLAYER_END);
            } else if (event == AeeEvent.AEE_EVENT_PROGRESS.getValue()) {  // 引擎计算进度事件
                int pos = -1;
                int len = -1;
                for (int i = 0; i < eventData.size(); i++) {
                    AiResponse aiOutput = eventData.get(i);
                    if (aiOutput.getKey().equals("progress_pos")) {
                        pos = NumberUtils.bytesToInt(aiOutput.getValue());
                    } else if (aiOutput.getKey().equals("progress_len")) {
                        len = NumberUtils.bytesToInt(aiOutput.getValue());
                    }
                }
                Log.d(TAG, "handleID:" + handleID + "进度:" + pos + "/" + len);
            }
        }

        @Override
        public void onError(int handleID, int err, String msg, Object usrContext) {
            String errInfo = "能力运行出错，错误码:"+err+",错误信息:"+msg;
            Log.d(TAG, errInfo);
            showInfo(errInfo);
            stop();


        }
    };

    /**
     * 开始合成
     */
    public int runTTS(XTTSParams params, String text) {
        showInfo("");
        if(audioTrack == null){
            mAudioPlayHandler.sendEmptyMessage(AUDIOPLAYER_INIT);
        }else{
            stop();
            mAudioPlayHandler.sendEmptyMessage(AUDIOPLAYER_START);
        }
        AiInput.Builder paramBuilder = AiInput.builder();
        paramBuilder.param("vcn", params.vcn); //必填参数,发音人：xiaoyan:中文 女 晓燕；xiaofeng:中文 男 晓峰；catherine:英文 女 catherine
        paramBuilder.param("language", params.language);//必填参数,语种：1:中文, 2:英文, 3:法语, 5:日语, 6:俄语, 9:德语, 15:意大利语, 16:韩语, 23:西班牙语, 48:阿拉伯语, 50:阿拉伯语（Eg）, 12:粤语, 8:印地语, 27:泰语
        paramBuilder.param("textEncoding","UTF-8");//必填参数,文本编码：GBK:GBK编码, UTF-8:UTF-8编码, Unicode:Unicode编码
        paramBuilder.param("pitch",params.pitch);//非必填,语调：最小值:0, 最大值:100
        paramBuilder.param("volume",params.volume);//非必填,音量：最小值:0, 最大值:100
        paramBuilder.param("speed",params.speed);//非必填,语速：最小值:0, 最大值:100
        //其他功能参数，请参考集成文档。
        aiHandle = AiHelper.getInst().start(ABILITYID, paramBuilder.build(), null);
        if (aiHandle.getCode() != 0) {
            String errinfo = "start失败:" + aiHandle.getCode();
            Log.d(TAG, errinfo);
            showInfo(errinfo);
            aiHandle = null;
            return ErrorCode.START_ERROR;
        }
        Log.d(TAG, "aiHandle.i:" + aiHandle.getI() + "," + aiHandle.getId());

        AiRequest.Builder dataBuilder = AiRequest.builder();
        //输入文本数据
        AiText input = AiText
                .get("text")
                .data(text) //text为String类型输入文本
                .valid();
        dataBuilder.payload(input);

        int ret = AiHelper.getInst().write(dataBuilder.build(), aiHandle);
        //ret 值为0 写入成功；非0失败，请参照文档中错误码部分排查
        if (ret != 0) {
            String errinfo = "write失败:" + ret;
            Log.d(TAG, errinfo);
            showInfo(errinfo);
            aiHandle = null;
            return ErrorCode.WRITE_ERROR;
        }
        return ErrorCode.SUCCESS;
    }

/**↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑SDK处理逻辑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑**/
/**↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓Demo界面相关逻辑↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓**/
    /**
     * 初始化界面控件
     */
    private void initView() {
        sp_vcn = findViewById(R.id.xtts_sp_vcn);
        sp_language = findViewById(R.id.xtts_sp_language);
        btn_start = findViewById(R.id.xtts_btn_start);
        ed_input = findViewById(R.id.xtts_ed_input);
        sb_pitch = findViewById(R.id.xtts_sb_pitch);
        sb_speed = findViewById(R.id.xtts_sb_speed);
        sb_volume = findViewById(R.id.xtts_sb_volume);
        tv_pitch_txt = findViewById(R.id.xtts_tv_pitch_txt);
        tv_speed_txt = findViewById(R.id.xtts_tv_speed_txt);
        tv_volume_txt = findViewById(R.id.xtts_tv_volume_txt);
        tv_err_info = findViewById(R.id.xtts_tv_showinfo);
        SpinnerAdapter vncAdapter = new SpinnerAdapter(this, XTTSParams.getVCN());
        sp_vcn.setAdapter(vncAdapter);
        SpinnerAdapter languageAdapter = new SpinnerAdapter(this, XTTSParams.getlanguage());
        sp_language.setAdapter(languageAdapter);
        sp_vcn.setOnItemSelectedListener(this);
        sp_language.setOnItemSelectedListener(this);
        btn_start.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                AudioTrackManager.getInstance().stopPlay();
                String text = ed_input.getText().toString();
                if (text != null && !"".equals(text)) {
                    try {
                        int result = runTTS(xttsParams,
                                new String(text.getBytes(), "utf-8"));
                    } catch (UnsupportedEncodingException e) {
                        e.printStackTrace();
                    }
                } else {
                    Toast.makeText(XTTSActivity.this, "未输入要合成的文本", Toast.LENGTH_LONG).show();
                }
            }
        });
        sb_pitch.setOnSeekBarChangeListener(this);
        sb_speed.setOnSeekBarChangeListener(this);
        sb_volume.setOnSeekBarChangeListener(this);
    }

    private void stop(){
        if(aiHandle!=null)
            AiHelper.getInst().end(aiHandle);
        mAudioPlayHandler.removeCallbacksAndMessages(null);
        mAudioPlayHandler.sendEmptyMessage(AUDIOPLAYER_END);
    }

    @Override
    protected void onStop() {
        super.onStop();
    }
    /**
     * 信息显示
     */
    private void showInfo(String text){
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                tv_err_info.setText(text+"\n");
            }
        });
    }
    /**
     * 获取语速，音量，语调控件结果
     */
    @Override
    public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
        switch (seekBar.getId()) {
            case R.id.xtts_sb_pitch:
                xttsParams.pitch = progress;
                tv_pitch_txt.setText(String.valueOf(progress));
                break;
            case R.id.xtts_sb_speed:
                xttsParams.speed = progress;
                tv_speed_txt.setText(String.valueOf(progress));
                break;
            case R.id.xtts_sb_volume:
                xttsParams.volume = progress;
                tv_volume_txt.setText(String.valueOf(progress));
                break;
            default:
                break;
        }
    }

    /**
     * 获取发音人，语种控件结果
     */
    @Override
    public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
        switch (parent.getId()) {
            case R.id.xtts_sp_vcn:
                xttsParams.vcn = ((ParamInfo) sp_vcn.getAdapter().getItem(position)).value;
                sp_language.setSelection(position);
                ed_input.setText(XTTSParams.testTxt().get(position));
                break;
            case R.id.xtts_sp_language:
                xttsParams.language =
                        Integer.parseInt(((ParamInfo) sp_language.getAdapter().getItem(position)).value);
                sp_vcn.setSelection(position);
                ed_input.setText(XTTSParams.testTxt().get(position));
                break;
            default:
                break;
        }
    }
/**↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑Demo界面相关逻辑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑**/
/**↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓音频播放器↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓↓**/
private static final int AUDIOPLAYER_INIT = 0x0000;
    private static final int AUDIOPLAYER_START = 0x0001;
    private static final int AUDIOPLAYER_WRITE = 0x0002;
    private static final int AUDIOPLAYER_END = 0x0003;
    private static final int SAMPLE_RATE = 16000; // 采样率
    private static final int CHANNEL_CONFIG = AudioFormat.CHANNEL_OUT_MONO; // 单声道输出
    private static final int AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT; // PCM 16位编码
    private AudioTrack audioTrack;
    private Handler mAudioPlayHandler;
    private boolean isPlaying = false;
    int count = 0;
    private Thread mAudioPlayThread = new Thread(new Runnable() {
        @Override
        public void run() {
            Looper.prepare();
            mAudioPlayHandler = new Handler(Looper.myLooper()){

                @Override
                public void handleMessage(@NonNull Message msg) {
                    super.handleMessage(msg);
                    switch(msg.what){
                        case AUDIOPLAYER_INIT:
                            Log.d(TAG,"audioInit");
                            int minBufferSize = AudioTrack.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT);
                            audioTrack = new AudioTrack(AudioManager.STREAM_MUSIC, SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT, minBufferSize, AudioTrack.MODE_STREAM);
                            mAudioPlayHandler.sendEmptyMessage(AUDIOPLAYER_START);
                            break;
                        case AUDIOPLAYER_START:
                            Log.d(TAG,"audioStart");
                            if(audioTrack!=null) {
                                isPlaying = true;
                                audioTrack.play();
                            }
                            break;
                        case AUDIOPLAYER_WRITE:
                            count ++;
                            if(count%5 == 0){
                                Log.d(TAG,"audioWrite");
                                count = 0;
                            }
                            Bundle bundle = (Bundle) msg.obj;
                            byte[] audioData = bundle.getByteArray("audio");
                            if(audioTrack!=null&&audioData.length>0){
                                audioTrack.write(audioData,0,audioData.length);
                            }
                            break;
                        case AUDIOPLAYER_END:
                            Log.d(TAG,"audioEnd");
                            if(audioTrack!=null&&isPlaying) {
                                audioTrack.stop();
                                isPlaying = false;
                            }
                            break;

                    }
                }
            };
            Looper.loop();
        }
    });
/**↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑音频播放器↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑**/



    @Override
    public void onStartTrackingTouch(SeekBar seekBar) {

    }

    @Override
    public void onStopTrackingTouch(SeekBar seekBar) {

    }

    @Override
    public void onNothingSelected(AdapterView<?> parent) {
    }
}

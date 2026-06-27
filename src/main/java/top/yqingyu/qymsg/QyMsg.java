package top.yqingyu.qymsg;

import com.alibaba.fastjson2.JSON;
import top.yqingyu.common.qydata.DataMap;
import top.yqingyu.common.utils.UUIDUtil;

import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;

import static top.yqingyu.qymsg.Dict.MSG_ID;
import static top.yqingyu.qymsg.Dict.QYMSG;

/**
 * QyMsg 传输对象
 *
 * @author YYJ
 * @version 1.0.0
 * @ClassNameQyMessage
 * @createTime 2022年07月12日 01:13:00
 */
@SuppressWarnings("all")
public class QyMsg implements Serializable {
    private final static long serialVersionUID = -1854823182151532168L;
    /**
     * 消息类型
     */
    private MsgType msgType;
    /**
     * 数据格式
     */
    private DataType dataType;

    /**
     * 来自谁的消息
     **/
    private String from;

    /**
     * 发给谁的消息
     */
    private String to;

    /**
     * 是否分区
     */
    private boolean segmentation;

    /**
     * 碎片ID
     */
    private String partition_id;
    /**
     * 分子
     */
    private Integer numerator;
    /**
     * 分母
     */
    private Integer denominator;
    /**
     * 消息体
     */
    private HashMap<String,Object> dataMap = new HashMap<>();
    /**
     * 消息体长度
     */
    private Integer bodySize = 0;

    public QyMsg(MsgType msgType, DataType dataType) {
        this.msgType = msgType;
        this.dataType = dataType;
    }

    public void putMsgId(String msgId) {
        this.dataMap.put(MSG_ID, msgId);
    }

    public String gainMsgId() {
        return (String) this.dataMap.get(MSG_ID);
    }

    public String genMsgId() {
        String s = UUIDUtil.randomUUID().toString2();
        this.dataMap.put(MSG_ID, s);
        return s;
    }

    public void putMsg(String msg) {
        this.dataMap.put(QYMSG, msg);
    }

    public void putMsg(Object msg) {
        this.dataMap.put("MSG", msg);

    }

    public QyMsg putMsgData(String msgKey, String msgValue) {
        this.dataMap.put(msgKey, msgValue);
        return this;
    }

    public QyMsg putMsgData(String msgKey, Object msgValue) {
        this.dataMap.put(msgKey, msgValue);
        return this;
    }

    public QyMsg clone() {
        var clone = new QyMsg(this.msgType, this.dataType);
        clone.from = this.from;
        clone.to = this.to;
        return clone;
    }

    public MsgType getMsgType() {
        return this.msgType;
    }

    public DataType getDataType() {
        return this.dataType;
    }

    public String getFrom() {
        return this.from;
    }

    public String getTo() {
        return this.to;
    }

    public boolean isSegmentation() {
        return this.segmentation;
    }

    public String getPartition_id() {
        return this.partition_id;
    }

    public Integer getNumerator() {
        return this.numerator;
    }

    public Integer getDenominator() {
        return this.denominator;
    }

    public HashMap<String, Object> getDataMap() {
        return dataMap;
    }

    public void setDataMap(HashMap<String, Object> dataMap) {
        this.dataMap = dataMap;
    }

    public void setDataType(DataType dataType) {
        this.dataType = dataType;
    }

    public void setFrom(String from) {
        this.from = from;
    }

    public void setTo(String to) {
        this.to = to;
    }

    public void setSegmentation(boolean segmentation) {
        this.segmentation = segmentation;
    }

    public void setPartition_id(String partition_id) {
        this.partition_id = partition_id;
    }

    public void setNumerator(Integer numerator) {
        this.numerator = numerator;
    }

    public void setDenominator(Integer denominator) {
        this.denominator = denominator;
    }

    public QyMsg setDataMap(DataMap dataMap) {
        this.dataMap = dataMap;
        return this;
    }
    public HashMap<String, Object> Data() {
        return this.dataMap;
    }

    public void setMsgType(MsgType msgType) {
        this.msgType = msgType;
    }

    public Integer getBodySize() {
        return bodySize;
    }

    public void setBodySize(Integer bodySize) {
        this.bodySize = bodySize;
    }

    public QyMsg(MsgType msgType, DataType dataType, String from, String to, boolean segmentation, String partition_id, Integer numerator, Integer denominator, DataMap dataMap, Integer bodySize) {
        this.msgType = msgType;
        this.dataType = dataType;
        this.from = from;
        this.to = to;
        this.segmentation = segmentation;
        this.partition_id = partition_id;
        this.numerator = numerator;
        this.denominator = denominator;
        this.dataMap = dataMap;
        this.bodySize = bodySize;
    }

    @Override
    public String toString() {
        return JSON.toJSONString(this);
    }
}

package securechat.protocol;

import securechat.crypto.CommunicationMode;
import securechat.crypto.KeyExchangeMethod;

import java.io.Serializable;

public class Message implements Serializable {
    private static final long serialVersionUID = 1L;

    private MessageType type;
    private CommunicationMode mode;
    private KeyExchangeMethod kexMethod;
    private String senderId;
    private String senderName;
    private String receiverId;
    private byte[] iv;
    private byte[] payload;
    private long timestamp;

    public Message() {
        this.timestamp = System.currentTimeMillis();
    }

    public Message(MessageType type, CommunicationMode mode, String senderId, String receiverId, byte[] payload) {
        this();
        this.type = type;
        this.mode = mode;
        this.senderId = senderId;
        this.receiverId = receiverId;
        this.payload = payload;
    }

    public Message copy() {
        Message c = new Message();
        c.type = type;
        c.mode = mode;
        c.kexMethod = kexMethod;
        c.senderId = senderId;
        c.senderName = senderName;
        c.receiverId = receiverId;
        c.iv = iv;
        c.payload = payload;
        c.timestamp = timestamp;
        return c;
    }

    public MessageType getType() {
        return type;
    }

    public void setType(MessageType type) {
        this.type = type;
    }

    public CommunicationMode getMode() {
        return mode;
    }

    public void setMode(CommunicationMode mode) {
        this.mode = mode;
    }

    public KeyExchangeMethod getKexMethod() {
        return kexMethod;
    }

    public void setKexMethod(KeyExchangeMethod kexMethod) {
        this.kexMethod = kexMethod;
    }

    public String getSenderId() {
        return senderId;
    }

    public String getSenderName() { return senderName; }

    public void setSenderId(String senderId) {
        this.senderId = senderId;
    }

    public void setSenderName(String senderName) { this.senderName = senderName; }

    public String getReceiverId() {
        return receiverId;
    }

    public void setReceiverId(String receiverId) {
        this.receiverId = receiverId;
    }

    public byte[] getIv() {
        return iv;
    }

    public void setIv(byte[] iv) {
        this.iv = iv;
    }

    public byte[] getPayload() {
        return payload;
    }

    public void setPayload(byte[] payload) {
        this.payload = payload;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }

    @Override
    public String toString() {
        return "Message{" +
                "type=" + type +
                ", mode=" + mode +
                ", kexMethod=" + kexMethod +
                ", senderId='" + senderId + '\'' +
                ", senderName='" + senderName + '\'' +
                ", receiverId='" + receiverId + '\'' +
                ", payloadLen=" + (payload != null ? payload.length : 0) +
                ", timestamp=" + timestamp +
                '}';
    }
}
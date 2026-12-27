package securechat.message;

import securechat.codec.Codec;
import securechat.codec.CodecException;
import securechat.protocol.ErrorCode;
import securechat.protocol.ErrorPayload;
import securechat.protocol.Identities;
import securechat.protocol.Message;
import securechat.protocol.MessageType;
import securechat.protocol.WelcomePayload;
import securechat.session.Session;

public final class ServerMessages {

    private final Codec codec;

    public ServerMessages(Codec codec) {
        this.codec = codec;
    }

    public Message welcome(Session session) throws CodecException {
        byte[] payload = codec.encode(new WelcomePayload(session.clientId(), session.displayName()));
        // mode: sunucu kontrol mesajlarında anlamsız, null bırakıyoruz
        return new Message(MessageType.WELCOME, null, Identities.SERVER, session.clientId(), payload);
    }

    /** receiverId null olabilir (henüz kimlik atanmamış istemciye hata dönerken). */
    public Message error(String receiverId, ErrorCode code, String text) throws CodecException {
        byte[] payload = codec.encode(new ErrorPayload(code, text));
        return new Message(MessageType.ERROR, null, Identities.SERVER, receiverId, payload);
    }
}

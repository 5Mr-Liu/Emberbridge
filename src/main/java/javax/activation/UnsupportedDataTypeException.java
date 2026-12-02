package javax.activation;

import java.io.IOException;

/** Java 8 Activation exception used by SilentLib's configuration and synchronization API. */
public class UnsupportedDataTypeException extends IOException {
    private static final long serialVersionUID = 9008287276399263653L;

    public UnsupportedDataTypeException() {}

    public UnsupportedDataTypeException(String message) {
        super(message);
    }
}

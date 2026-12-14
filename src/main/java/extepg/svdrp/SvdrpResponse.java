package extepg.svdrp;

import java.util.List;

public record SvdrpResponse(List<String> data, int code) {
    public SvdrpResponse(int code, List<String> data) {
        this(data, code);
    }

    @Override
    public String toString() {
        return "Response [code=" + code + ", data=" + data + "]";
    }
}

package gal.usc.etse.es.motorhome.exception;

public class RateLimitExceededException extends RuntimeException {
    private final long waitSeconds;

    public RateLimitExceededException(String message, long waitSeconds){
        super(message);
        this.waitSeconds=waitSeconds;
    }

    public long getWaitSeconds() {
        return waitSeconds;
    }
}

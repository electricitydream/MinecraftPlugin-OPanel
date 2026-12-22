package net.opanel.velocity_4;

import net.opanel.logger.Loggable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class LoggerImpl extends Loggable {
    private static final Logger LOGGER = LoggerFactory.getLogger("OPanel");

    @Override
    public void info(String msg) {
        LOGGER.info(msg);
    }

    @Override
    public void warn(String msg) {
        LOGGER.warn(msg);
    }

    @Override
    public void error(String msg) {
        LOGGER.error(msg);
    }
}

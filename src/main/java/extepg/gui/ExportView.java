package extepg.gui;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.streams.DownloadHandler;
import com.vaadin.flow.server.streams.DownloadResponse;
import com.vaadin.flow.server.streams.InputStreamDownloadHandler;
import extepg.dao.GuiDao;
import io.quarkus.logging.Log;
import jakarta.enterprise.inject.spi.CDI;

import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Supplier;

@Route(layout = MainLayout.class)
public class ExportView extends Div {

    private final GuiDao guiDao;

    public ExportView() {
        guiDao = CDI.current().select(GuiDao.class).get();

        VerticalLayout layout = new VerticalLayout();

        Anchor epgExportAnchor = new Anchor();
        epgExportAnchor.setHref(streamEpg("epg.data"));
        Button epgExport = new Button(I18n.t("export.epg"));
        epgExportAnchor.add(epgExport);

        /* Not yet implemented
        Anchor timerExportAnchor = new Anchor();
        timerExportAnchor.setHref(downloadFile("timers.conf", guiDao.exportTimer()));
        Button exportTimer = new Button("Export Timer");
        timerExportAnchor.add(exportTimer);

        Anchor channelsExportAnchor = new Anchor();
        channelsExportAnchor.setHref(downloadFile("channels.conf", guiDao.exportChannels()));
        Button exportChannels = new Button("Export Channels");
        channelsExportAnchor.add(exportChannels);
        */

        Anchor channelMappingExportAnchor = new Anchor();
        channelMappingExportAnchor.setHref(downloadFile("channelmap.conf", guiDao::exportChannelMapping));
        Button exportChannelMapping = new Button(I18n.t("export.channelmapping"));
        channelMappingExportAnchor.add(exportChannelMapping);

        layout.add(epgExportAnchor, /* timerExportAnchor, channelsExportAnchor, */channelMappingExportAnchor);
        add(layout);

        setSizeFull();
    }

    private static void notifyError(UI ui, Supplier<String> message) {
        if (ui == null) {
            return;
        }

        try {
            ui.access(() -> Notification.show(message.get(), 5000, Notification.Position.MIDDLE));
        } catch (UIDetachedException e) {
            // View closed
        }
    }

    private InputStreamDownloadHandler downloadFile(String fileName, Supplier<String> contentSupplier) {
        return DownloadHandler.fromInputStream(event -> {
            try {
                String content = contentSupplier.get();
                if (content == null) {
                    notifyError(event.getUI(), () -> I18n.t("export.failed", fileName));
                    return DownloadResponse.error(500);
                }

                byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
                return new DownloadResponse(
                        new ByteArrayInputStream(bytes),
                        fileName,
                        "text/plain",
                        bytes.length);
            } catch (Exception e) {
                Log.errorf(e, "Export of %s failed", fileName);
                notifyError(event.getUI(), () -> I18n.t("export.failed.reason", fileName, I18n.message(e)));
                return DownloadResponse.error(500);
            }
        });
    }

    private DownloadHandler streamEpg(String fileName) {
        return event -> {
            Path tmp = null;
            try {
                try {
                    tmp = Files.createTempFile("extepg-export-", ".data");
                    try (OutputStream fileOut = new BufferedOutputStream(Files.newOutputStream(tmp))) {
                        guiDao.exportEpg(fileOut);
                    }
                } catch (IllegalStateException | IOException e) {
                    Log.errorf(e, "Export of %s failed", fileName);
                    event.getResponse().setStatus(500);
                    notifyError(event.getUI(), () -> I18n.t("export.failed.reason", fileName, I18n.message(e)));
                    return;
                }

                event.setFileName(fileName);
                event.setContentType("text/plain");
                event.setContentLength(Files.size(tmp));
                try (OutputStream out = event.getOutputStream()) {
                    Files.copy(tmp, out);
                }
            } finally {
                if (tmp != null) {
                    Files.deleteIfExists(tmp);
                }
            }
        };
    }
}

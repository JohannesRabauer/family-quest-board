package de.rabauer.familyboard.service;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;

import org.jboss.logging.Logger;
import org.jboss.resteasy.reactive.multipart.FileUpload;

import de.rabauer.familyboard.FamilyConfig;
import de.rabauer.familyboard.model.AppUser;
import de.rabauer.familyboard.model.Task;
import de.rabauer.familyboard.model.TaskAttachment;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/**
 * Photos on tasks. Browsers shrink photos before uploading; the server checks the file really is an
 * image, stores it in the uploads folder and makes a small thumbnail for galleries and cards.
 */
@ApplicationScoped
public class AttachmentService {

    private static final Logger LOG = Logger.getLogger(AttachmentService.class);

    static final long MAX_BYTES = 12L * 1024 * 1024;
    static final int MAX_PER_TASK = 30;
    static final int THUMB_SIZE = 480;

    @Inject
    FamilyConfig config;

    @Inject
    TimeService time;

    @Inject
    TaskService tasks;

    @Inject
    HistoryService history;

    public Path dir() {
        return Path.of(config.uploadsDir()).toAbsolutePath();
    }

    /** Whether {@code me} may add photos to the task: parents and the kid it belongs to. */
    public static boolean canAdd(AppUser me, Task task) {
        return Permissions.canContribute(me, task);
    }

    public static boolean canDelete(AppUser me, TaskAttachment attachment) {
        return me.isParent() || attachment.uploader.id.equals(me.id);
    }

    @Transactional
    public List<TaskAttachment> add(long taskId, List<FileUpload> files, AppUser me) {
        Task task = tasks.find(taskId);
        Permissions.require(canAdd(me, task));
        List<FileUpload> images = files == null ? List.of() : files.stream().filter(f -> f.size() > 0).toList();
        if (TaskAttachment.count("task", task) + images.size() > MAX_PER_TASK) {
            throw new BusinessException("error_too_many_photos");
        }
        return images.stream().map(file -> store(task, file, me)).toList();
    }

    /** A checked image saved in the uploads folder, with its thumbnail if one could be made. */
    public record StoredImage(String name, String thumb, String type) {
    }

    /** Checks that the upload is an image of acceptable size and saves it with a thumbnail. */
    public StoredImage saveImage(FileUpload file) {
        if (file.size() > MAX_BYTES) {
            throw new BusinessException("error_image_too_big");
        }
        String type = sniff(file.uploadedFile());
        if (type == null) {
            throw new BusinessException("error_image_type");
        }
        String base = UUID.randomUUID().toString();
        String stored = base + "." + type.substring("image/".length());
        try {
            Files.createDirectories(dir());
            Files.copy(file.uploadedFile(), dir().resolve(stored));
        } catch (IOException e) {
            throw new IllegalStateException("Could not store photo", e);
        }
        return new StoredImage(stored, thumbnail(dir().resolve(stored), base + "-thumb.jpg"), type);
    }

    /** Removes saved image files (missing ones are ignored). */
    public void deleteImage(String name, String thumb) {
        for (String file : new String[] {name, thumb}) {
            if (file == null) {
                continue;
            }
            try {
                Files.deleteIfExists(dir().resolve(file));
            } catch (IOException e) {
                LOG.warnf(e, "Could not delete %s", file);
            }
        }
    }

    private TaskAttachment store(Task task, FileUpload file, AppUser me) {
        StoredImage image = saveImage(file);
        String stored = image.name();
        TaskAttachment attachment = new TaskAttachment();
        attachment.task = task;
        attachment.uploader = me;
        attachment.fileName = TaskForm.blankToNull(file.fileName(), 200) == null ? stored : TaskForm.blankToNull(file.fileName(), 200);
        attachment.contentType = image.type();
        attachment.size = file.size();
        attachment.storedName = stored;
        attachment.thumbName = image.thumb();
        attachment.createdAt = time.instant();
        attachment.persist();
        history.record(task, me, de.rabauer.familyboard.model.TaskEvent.Type.PHOTO_ADDED, attachment.fileName);
        return attachment;
    }

    @Transactional
    public Task delete(long id, AppUser me) {
        TaskAttachment attachment = find(id);
        Permissions.require(canDelete(me, attachment));
        Task task = attachment.task;
        deleteFiles(attachment);
        attachment.delete();
        history.record(task, me, de.rabauer.familyboard.model.TaskEvent.Type.PHOTO_DELETED, attachment.fileName);
        return task;
    }

    /** Removes all photos (rows and files) of a task that is about to be deleted. */
    public void deleteAllOf(Task task) {
        for (TaskAttachment attachment : TaskAttachment.<TaskAttachment>list("task", task)) {
            deleteFiles(attachment);
            attachment.delete();
        }
    }

    public TaskAttachment find(long id) {
        TaskAttachment attachment = TaskAttachment.findById(id);
        if (attachment == null) {
            throw new BusinessException("error_not_found");
        }
        return attachment;
    }

    /** The file to send: the thumbnail when asked for and available, else the photo. */
    public Path file(TaskAttachment attachment, boolean thumb) {
        String name = thumb && attachment.thumbName != null ? attachment.thumbName : attachment.storedName;
        return dir().resolve(name);
    }

    private void deleteFiles(TaskAttachment attachment) {
        try {
            Files.deleteIfExists(dir().resolve(attachment.storedName));
            if (attachment.thumbName != null) {
                Files.deleteIfExists(dir().resolve(attachment.thumbName));
            }
        } catch (IOException e) {
            LOG.warnf(e, "Could not delete photo %s", attachment.storedName);
        }
    }

    /** The image type from the file's first bytes, or {@code null} when it is not a supported image. */
    static String sniff(Path file) {
        byte[] head = new byte[12];
        int read;
        try (InputStream in = Files.newInputStream(file)) {
            read = in.readNBytes(head, 0, head.length);
        } catch (IOException e) {
            return null;
        }
        if (read >= 3 && (head[0] & 0xff) == 0xff && (head[1] & 0xff) == 0xd8 && (head[2] & 0xff) == 0xff) {
            return "image/jpeg";
        }
        if (read >= 8 && (head[0] & 0xff) == 0x89 && head[1] == 'P' && head[2] == 'N' && head[3] == 'G') {
            return "image/png";
        }
        if (read >= 6 && head[0] == 'G' && head[1] == 'I' && head[2] == 'F' && head[3] == '8') {
            return "image/gif";
        }
        if (read >= 12 && head[0] == 'R' && head[1] == 'I' && head[2] == 'F' && head[3] == 'F'
                && head[8] == 'W' && head[9] == 'E' && head[10] == 'B' && head[11] == 'P') {
            return "image/webp";
        }
        return null;
    }

    /**
     * Writes a JPEG of at most {@link #THUMB_SIZE} pixels per side. Large images are read with
     * subsampling, so even a full-size camera photo needs little memory on the Pi.
     *
     * @return the thumbnail's file name, or {@code null} when the format cannot be read (e.g. WebP)
     */
    static String thumbnail(Path source, String name) {
        try (ImageInputStream in = ImageIO.createImageInputStream(source.toFile())) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                return null;
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                ImageReadParam param = reader.getDefaultReadParam();
                int step = Math.max(1, Math.max(width, height) / (THUMB_SIZE * 2));
                param.setSourceSubsampling(step, step, 0, 0);
                BufferedImage image = reader.read(0, param);
                double scale = Math.min(1.0, (double) THUMB_SIZE / Math.max(image.getWidth(), image.getHeight()));
                int w = Math.max(1, (int) Math.round(image.getWidth() * scale));
                int h = Math.max(1, (int) Math.round(image.getHeight() * scale));
                BufferedImage thumb = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = thumb.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, w, h);
                g.drawImage(image, 0, 0, w, h, null);
                g.dispose();
                writeJpeg(thumb, source.resolveSibling(name));
                return name;
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            LOG.debugf(e, "No thumbnail for %s", source);
            return null;
        }
    }

    private static void writeJpeg(BufferedImage image, Path target) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        try (ImageOutputStream out = ImageIO.createImageOutputStream(target.toFile())) {
            writer.setOutput(out);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(0.82f);
            writer.write(null, new IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }
    }
}

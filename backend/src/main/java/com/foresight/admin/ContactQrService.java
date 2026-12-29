package com.foresight.admin;

import com.foresight.domain.Times;
import com.foresight.entity.SiteConfig;
import com.foresight.entity.User;
import com.foresight.exception.ApiException;
import com.foresight.repository.SiteConfigRepository;
import com.foresight.service.AdminService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.*;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.regex.Pattern;

/**
 * 联系作者二维码。按文件内容（magic bytes）识别 PNG / JPEG / WebP，解码后重新编码为 PNG，去掉 EXIF 等元数据；
 * 文件名随机生成，只在配置目录 app.upload.dir 内读写，并校验路径不越出该目录。
 */
@Service
public class ContactQrService {
    private static final Logger log = LoggerFactory.getLogger(ContactQrService.class);
    public static final int MAX_BYTES = 2 * 1024 * 1024;
    static final int MAX_SIDE = 4096;
    static final String KEY_FILE = "contact_qr_file";
    static final String KEY_TIME = "contact_qr_updated_at";
    public static final String PUBLIC_PATH = "/api/v1/site/contact-qr";
    private static final Pattern SAFE_NAME = Pattern.compile("^contact-qr-[0-9a-f]{32}\\.png$");
    private static final SecureRandom RND = new SecureRandom();

    private final SiteConfigRepository repo;
    private final AdminService admin;
    private final Path dir;

    public ContactQrService(SiteConfigRepository repo, AdminService admin, @Value("${app.upload.dir:./uploads}") String dir) {
        this.repo = repo; this.admin = admin;
        this.dir = Paths.get(dir).toAbsolutePath().normalize();
    }

    public record ContactQr(String url, String updatedAt) {}
    public record Image(byte[] bytes, String etag) {}

    private String get(String key) { return repo.findById(key).map(SiteConfig::getValue).filter(v -> v != null && !v.isBlank()).orElse(null); }

    private void put(String key, String value) {
        SiteConfig c = repo.findById(key).orElseGet(() -> new SiteConfig(key, null, null));
        c.setValue(value);
        c.setUpdatedAt(Times.now());
        repo.save(c);
    }

    /** 解析存储文件名并确认位于上传目录内；非法或不存在时返回 null。 */
    Path resolve(String name) {
        if (name == null || !SAFE_NAME.matcher(name).matches()) return null;
        Path p = dir.resolve(name).normalize();
        if (!p.startsWith(dir) || !p.getParent().equals(dir)) return null;
        return p;
    }

    @Transactional(readOnly = true)
    public ContactQr view() {
        String name = get(KEY_FILE);
        Path p = resolve(name);
        if (p == null || !Files.isRegularFile(p)) return new ContactQr(null, get(KEY_TIME));
        String version = name.substring("contact-qr-".length(), "contact-qr-".length() + 8);
        return new ContactQr(PUBLIC_PATH + "?v=" + version, get(KEY_TIME));
    }

    public String contactQrUrl() { return view().url(); }

    @Transactional(readOnly = true)
    public Image read() {
        Path p = resolve(get(KEY_FILE));
        if (p == null || !Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)) return null;
        try {
            return new Image(Files.readAllBytes(p), p.getFileName().toString());
        } catch (IOException e) {
            return null;
        }
    }

    public static String detect(byte[] b) {
        if (b.length >= 8 && (b[0] & 0xff) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G' && b[4] == 0x0d && b[5] == 0x0a && b[6] == 0x1a && b[7] == 0x0a) return "png";
        if (b.length >= 3 && (b[0] & 0xff) == 0xff && (b[1] & 0xff) == 0xd8 && (b[2] & 0xff) == 0xff) return "jpeg";
        if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F' && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') return "webp";
        return null;
    }

    static byte[] reencode(byte[] in) {
        if (detect(in) == null) throw ApiException.invalid("file", "只支持 PNG、JPG、WebP 图片");
        try (ImageInputStream iis = ImageIO.createImageInputStream(new ByteArrayInputStream(in))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
            if (!readers.hasNext()) throw ApiException.invalid("file", "图片无法解析");
            ImageReader reader = readers.next();
            try {
                reader.setInput(iis, true, true);
                int w = reader.getWidth(0), h = reader.getHeight(0);
                if (w <= 0 || h <= 0 || w > MAX_SIDE || h > MAX_SIDE) throw ApiException.invalid("file", "图片尺寸不能超过 " + MAX_SIDE + "×" + MAX_SIDE);
                BufferedImage img = reader.read(0);
                BufferedImage clean = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_ARGB);
                clean.getGraphics().drawImage(img, 0, 0, null);
                var out = new java.io.ByteArrayOutputStream();
                if (!ImageIO.write(clean, "png", out)) throw ApiException.invalid("file", "图片无法解析");
                return out.toByteArray();
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof ApiException a) throw a;
            throw ApiException.invalid("file", "图片无法解析");
        }
    }

    public ContactQr upload(User adminUser, MultipartFile file, String ip) {
        if (file == null || file.isEmpty()) throw ApiException.invalid("file", "请选择要上传的图片");
        if (file.getSize() > MAX_BYTES) throw ApiException.invalid("file", "图片不能超过 2MB");
        byte[] in;
        try { in = file.getBytes(); } catch (IOException e) { throw ApiException.invalid("file", "读取图片失败"); }
        if (in.length > MAX_BYTES) throw ApiException.invalid("file", "图片不能超过 2MB");
        byte[] png = reencode(in);
        byte[] rnd = new byte[16];
        RND.nextBytes(rnd);
        String name = "contact-qr-" + HexFormat.of().formatHex(rnd) + ".png";
        Path target = resolve(name);
        if (target == null) throw new IllegalStateException("bad generated name");
        String old = get(KEY_FILE);
        try {
            Files.createDirectories(dir);
            Path tmp = Files.createTempFile(dir, "upload-", ".tmp");
            Files.write(tmp, png);
            Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            log.error("save contact qr failed", e);
            throw new ApiException(com.foresight.exception.ErrorCode.INTERNAL, "保存图片失败");
        }
        String now = Times.format(Times.now());
        put(KEY_FILE, name);
        put(KEY_TIME, now);
        deleteQuietly(old, name);
        admin.audit(adminUser.getId(), "UPLOAD_CONTACT_QR", "SITE_CONFIG", "contact_qr", ip, "bytes=" + png.length);
        return view();
    }

    @Transactional
    public ContactQr remove(User adminUser, String ip) {
        String old = get(KEY_FILE);
        put(KEY_FILE, "");
        String now = Times.format(Times.now());
        put(KEY_TIME, now);
        deleteQuietly(old, null);
        admin.audit(adminUser.getId(), "DELETE_CONTACT_QR", "SITE_CONFIG", "contact_qr", ip, old == null ? "none" : "deleted");
        return new ContactQr(null, now);
    }

    private void deleteQuietly(String name, String keep) {
        if (name == null || name.equals(keep)) return;
        Path p = resolve(name);
        if (p == null) return;
        try { Files.deleteIfExists(p); } catch (IOException e) { log.warn("delete old contact qr failed: {}", e.toString()); }
    }
}

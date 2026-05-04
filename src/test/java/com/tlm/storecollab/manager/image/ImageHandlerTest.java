package com.tlm.storecollab.manager.image;

import com.tlm.storecollab.manager.image.ImageHandler;
import com.tlm.storecollab.manager.image.ImageHandler.ImageInfo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Iterator;

import static org.junit.jupiter.api.Assertions.*;

public class ImageHandlerTest {

    @Test
    @DisplayName("从有效的JPEG图片中提取信息（child.jpg）")
    void testExtractImageInfoFromJpg() throws Exception {
        InputStream is = getClass().getResourceAsStream("/static/child.jpg");
        assertNotNull(is, "测试图片 static/child.jpg 不存在");

        File tempFile = File.createTempFile("child", ".jpg");
        tempFile.deleteOnExit();
        Files.copy(is, tempFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
        is.close();

        ImageInfo info = ImageHandler.extractImageInfo(tempFile);

        assertNotNull(info);
        assertEquals("jpeg", info.getFormat());
        assertTrue(info.getWidth() > 0);
        assertTrue(info.getHeight() > 0);
        assertEquals(1, info.getFrameCount());
        assertNotNull(info.getMd5());
        assertEquals(32, info.getMd5().length());
        assertNotNull(info.getAve());
        assertTrue(info.getAve().startsWith("0x"));

        System.out.println(info);
    }

    @Test
    @DisplayName("从程序生成的JPEG图片中提取信息")
    void testExtractImageInfoFromGeneratedJpg() throws Exception {
        BufferedImage img = new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(100, 150, 200));
        g.fillRect(0, 0, 10, 10);
        g.dispose();

        File tempFile = File.createTempFile("test", ".jpg");
        tempFile.deleteOnExit();
        ImageIO.write(img, "jpg", tempFile);

        ImageInfo info = ImageHandler.extractImageInfo(tempFile);

        assertNotNull(info);
        assertEquals("jpeg", info.getFormat());
        assertEquals(10, info.getWidth());
        assertEquals(10, info.getHeight());
        assertEquals(1, info.getFrameCount());
        assertNotNull(info.getMd5());
        assertEquals(32, info.getMd5().length());
        assertNotNull(info.getAve());
        assertTrue(info.getAve().startsWith("0x"));
    }

    @Test
    @DisplayName("从非图片文件中提取信息应抛出IOException")
    void testExtractImageInfoFromInvalidFile() throws Exception {
        File tempFile = File.createTempFile("test", ".txt");
        tempFile.deleteOnExit();
        Files.write(tempFile.toPath(), "not an image".getBytes());

        assertThrows(IOException.class, () -> ImageHandler.extractImageInfo(tempFile));
    }

    @Test
    @DisplayName("相同文件多次提取的MD5应保持一致")
    void testMd5Consistency() throws Exception {
        BufferedImage img = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.GREEN);
        g.fillRect(0, 0, 8, 8);
        g.dispose();

        File tempFile = File.createTempFile("test", ".jpg");
        tempFile.deleteOnExit();
        ImageIO.write(img, "jpg", tempFile);

        ImageInfo info1 = ImageHandler.extractImageInfo(tempFile);
        ImageInfo info2 = ImageHandler.extractImageInfo(tempFile);

        assertEquals(info1.getMd5(), info2.getMd5());
    }

    @Test
    @DisplayName("ImageInfo的toString应包含关键字段")
    void testImageInfoToString() {
        ImageInfo info = new ImageInfo();
        info.setFormat("png");
        info.setMd5("d41d8cd98f00b204e9800998ecf8427e");
        info.setWidth(1920);
        info.setHeight(1080);
        info.setHorizontalDpi(96);
        info.setVerticalDpi(96);
        info.setBitDepth(24);
        info.setQuality(100);
        info.setAve("0xFFFFFF");
        info.setFrameCount(1);

        String str = info.toString();

        assertTrue(str.contains("png"));
        assertTrue(str.contains("d41d8cd98f00b204e9800998ecf8427e"));
        assertTrue(str.contains("1920"));
        assertTrue(str.contains("1080"));
        assertTrue(str.contains("24"));
        assertTrue(str.contains("100"));
        assertTrue(str.contains("0xFFFFFF"));
    }

    private byte[] toByteArray(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int n;
        while ((n = input.read(buffer)) != -1) {
            output.write(buffer, 0, n);
        }
        return output.toByteArray();
    }
}

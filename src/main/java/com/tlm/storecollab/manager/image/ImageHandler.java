package com.tlm.storecollab.manager.image;

import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import javax.imageio.*;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import java.awt.image.BufferedImage;
import java.awt.image.Raster;
import java.awt.image.WritableRaster;
import java.io.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Iterator;
import java.util.Locale;

@Slf4j
public class ImageHandler {

    public static ImageInfo extractImageInfo(File imageFile) throws IOException {
        ImageInfo info = new ImageInfo();

        // 1. 获取 MD5 (文件完整性校验)
        info.setMd5(getFileMd5(imageFile));

        try (ImageInputStream iis = ImageIO.createImageInputStream(imageFile)) {
            // 2. 获取通用的 ImageReader (自动适配格式)
            Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
            if (!readers.hasNext()) {
                throw new IOException("无法识别图片格式: " + imageFile.getName());
            }
            ImageReader reader = readers.next();
            reader.setInput(iis, false, false);

            // 3. 获取基础属性
            info.setFormat(reader.getFormatName().toLowerCase(Locale.ROOT));
            info.setWidth(reader.getWidth(0));
            info.setHeight(reader.getHeight(0));
            info.setFrameCount(reader.getNumImages(true));

            // 4. 通用元数据提取 (核心部分)
            IIOMetadata metadata = reader.getImageMetadata(0);
            parseUniversalMetadata(metadata, info);

            // 5. 通用位深度提取
            info.setBitDepth(parseUniversalBitDepth(metadata, reader));

            // 6. 通用主色调计算 (AVE)
            info.setAve(getAverageColor(reader));

            reader.dispose();
        }
        return info;
    }

    /**
     * 解析标准元数据树 "javax_imageio_1.0"
     * 这适用于 JPEG, PNG, TIFF, BMP, GIF 等所有标准格式
     */
    private static void parseUniversalMetadata(IIOMetadata metadata, ImageInfo info) {
        // 获取标准元数据树
        IIOMetadataNode root = (IIOMetadataNode) metadata.getAsTree("javax_imageio_1.0");
        if (root == null) {
            return;
        }

        // --- 1. 解析 DPI (分辨率) ---
        // 路径: Dimension -> HorizontalPixelSize / VerticalPixelSize
        // 注意：value 通常是以毫米为单位的浮点数，或者是一个分数
        IIOMetadataNode dimension = getChildNode(root, "Dimension");
        if (dimension != null) {
            info.setHorizontalDpi(parseDpi(dimension, "HorizontalPixelSize"));
            info.setVerticalDpi(parseDpi(dimension, "VerticalPixelSize"));
        }

        // --- 2. 解析质量 (Quality) ---
        // 标准树中通常没有直接的 "Quality" 字段。
        // JPEG 的质量隐藏在 Compression 节点中，PNG 是无损的。
        // 这里尝试从 Compression 节点推断，或者直接设为 -1 (未知)
        IIOMetadataNode compression = getChildNode(root, "Compression");
        if (compression != null) {
            // 尝试读取 compressionQuality (部分插件支持)
            String qualityStr = compression.getAttribute("compressionQuality");
            if (qualityStr != null && !qualityStr.isEmpty()) {
                try {
                    info.setQuality((int) (Float.parseFloat(qualityStr) * 100));
                } catch (NumberFormatException e) {
                    info.setQuality(-1);
                }
            } else {
                // 如果是无损格式 (如 PNG)，通常认为是最高质量
                String type = compression.getAttribute("compressionTypeName");
                if ("Deflate".equalsIgnoreCase(type) || "None".equalsIgnoreCase(type)) {
                    info.setQuality(100);
                }
            }
        }
    }

    private static int parseUniversalBitDepth(IIOMetadata metadata, ImageReader reader) throws IOException {
        // 1. 优先尝试从标准元数据树中获取位深度
        IIOMetadataNode root = (IIOMetadataNode) metadata.getAsTree("javax_imageio_1.0");
        if (root != null) {
            // 1.1 尝试从 ImageType 节点获取 dataType
            IIOMetadataNode type = (IIOMetadataNode) root.getElementsByTagName("ImageType").item(0);
            if (type != null) {
                String dataType = type.getAttribute("dataType");
                if ("BYTE".equalsIgnoreCase(dataType)) return 8;
                if ("SHORT".equalsIgnoreCase(dataType)) return 16;
                if ("USHORT".equalsIgnoreCase(dataType)) return 16;
            }

            // 1.2 尝试从 Samples 节点获取具体的 bitDepth
            IIOMetadataNode samples = (IIOMetadataNode) root.getElementsByTagName("Samples").item(0);
            if (samples != null) {
                IIOMetadataNode sample = (IIOMetadataNode) samples.getElementsByTagName("Sample").item(0);
                if (sample != null) {
                    return Integer.parseInt(sample.getAttribute("bitDepth"));
                }
            }
        }

        // 2. 备选方案：如果元数据中没有，则通过读取图像来推断
        // 使用 reader.read(0) 获取 BufferedImage
        java.awt.image.BufferedImage img = reader.read(0);
        // 使用 getPixelSize() 获取单个像素的总位数，然后除以分量数
        // 或者使用 getComponentSize(0) 获取第一个颜色分量的位数
        return img.getColorModel().getComponentSize(0);
    }

    // --- 辅助工具方法 ---

    private static int parseDpi(IIOMetadataNode dimensionNode, String tagName) {
        IIOMetadataNode node = getChildNode(dimensionNode, tagName);
        if (node != null) {
            String value = node.getAttribute("value");
            if (value != null && !value.isEmpty()) {
                try {
                    // 标准单位通常是毫米，DPI = 25.4 / 毫米
                    // 有些实现可能是微米，需注意
                    float mm = Float.parseFloat(value);
                    if (mm > 0) {
                        return Math.round(25.4f / mm);
                    }
                } catch (NumberFormatException e) {
                    // 忽略解析错误
                }
            }
        }
        return -1; // 未找到
    }

    private static IIOMetadataNode getChildNode(IIOMetadataNode parent, String name) {
        // 简单的查找子节点方法
        for (int i = 0; i < parent.getLength(); i++) {
            if (parent.item(i).getNodeName().equalsIgnoreCase(name)) {
                return (IIOMetadataNode) parent.item(i);
            }
        }
        return null;
    }

    private static String getFileMd5(File file) throws IOException {
        try (FileInputStream fis = new FileInputStream(file)) {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] buffer = new byte[8192];
            int bytesRead;
            while ((bytesRead = fis.read(buffer)) != -1) {
                md.update(buffer, 0, bytesRead);
            }
            byte[] digest = md.digest();
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("MD5 算法不可用", e);
        }
    }

    private static String getAverageColor(ImageReader reader) throws IOException {
        BufferedImage image = reader.read(0);
        WritableRaster raster = image.getRaster();
        int width = raster.getWidth();
        int height = raster.getHeight();
        int[] pixels = raster.getPixels(0, 0, width, height, (int[]) null);

        long sumR = 0, sumG = 0, sumB = 0;
        int pixelCount = width * height;
        int numBands = raster.getNumBands();

        // 假设是 RGB 或 RGBA 格式，取前三个通道
        for (int i = 0; i < pixelCount; i++) {
            sumR += pixels[i * numBands];
            sumG += pixels[i * numBands + 1];
            sumB += pixels[i * numBands + 2];
        }

        int avgR = (int) (sumR / pixelCount);
        int avgG = (int) (sumG / pixelCount);
        int avgB = (int) (sumB / pixelCount);

        return String.format("0x%02X%02X%02X", avgR, avgG, avgB);
    }

    // --- 内部数据类 ---
    @Data
    public static class ImageInfo {
        private String md5;
        private String format;
        private int width;
        private int height;
        private int quality = -1;
        private String ave;
        private int frameCount = 1;
        private int bitDepth;
        private int verticalDpi;
        private int horizontalDpi;


        @Override
        public String toString() {
            return "ImageInfo{" +
                    "format='" + format + '\'' +
                    ", md5='" + md5 + '\'' +
                    ", width=" + width +
                    ", height=" + height +
                    ", dpi=" + horizontalDpi + "x" + verticalDpi +
                    ", bitDepth=" + bitDepth +
                    ", quality=" + quality +
                    ", ave='" + ave + '\'' +
                    ", frames=" + frameCount +
                    '}';
        }
    }

}

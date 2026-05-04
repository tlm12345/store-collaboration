package com.tlm.storecollab.manager.baidu;

import cn.hutool.core.util.ObjectUtil;
import com.microsoft.playwright.*;
import com.microsoft.playwright.options.LoadState;
import com.microsoft.playwright.options.WaitForSelectorState;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * author: tlm
 */

//@Component
@Slf4j
public class QuerySimilarPicture {

    private static final Playwright playwright;
    private static final Browser browser;
    private static final BrowserContext context;

    static {
        playwright = Playwright.create();
        // 1. 启动浏览器配置
        browser = playwright.chromium().launch(new BrowserType.LaunchOptions()
                .setHeadless(true) // 设为 true 无头模式
                .setArgs(java.util.Arrays.asList(
                        "--disable-blink-features=AutomationControlled",
                        "--no-sandbox"
                )));

        // 2. 创建上下文，设置 User-Agent 模拟真实用户
        context = browser.newContext(new Browser.NewContextOptions()
                .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36")
                .setViewportSize(1920, 1080));
    }

    @Resource
    private RedisTemplate<String, Object> redisTemplate;
    private static Page newPage(){
        Page page = context.newPage();

        // 3. 注入 JS 脚本，隐藏自动化特征 (防止被百度识别为机器人)
        String script = "Object.defineProperty(navigator, 'webdriver', { get: () => undefined });";
        page.addInitScript(script);
        return page;
    }


    // 百度 以图搜图 网址
    private static final String BAIDU_SIMPIC_SEARCH_URL = "https://graph.baidu.com/pcpage/index?tpl_from=pc";
    /**
     * 根据提供的url图像地址，查找相似图片地址
     * @param imageUrl 图像url地址
     * @param num 希望查询到的图片地址数量
     * @return
     */
    public static List<String> querySimPicByUrl(String imageUrl, int num){
        /**
         * 基本原理： 通过playwright模拟浏览器操作，利用百度 以图搜图 查询。
         * 注意： num不提供保证， 可能会少于num， 且num不能大于30。
         * 页面加载默认显示30个相似图片， 超过30，需要模拟浏览器向下滑动，这里为了减少复杂性，不提供更强大的支持。
         */
        Page page = newPage();

        // 开始用户流程， 输入目标图片url并模拟点击 提交按钮
        try {
            System.out.println("正在访问百度以图搜图页面...");
            // 直接访问百度识图主页
            page.navigate(BAIDU_SIMPIC_SEARCH_URL);

            // 等待页面核心资源加载完成
            page.waitForLoadState(LoadState.NETWORKIDLE);
            // 额外等待一下，确保动态渲染的 Vue/React 组件已就绪
            page.waitForTimeout(5000);

            // ---------------------------------------------------------
            // 4. 定位并操作输入框
            // ---------------------------------------------------------
            System.out.println("正在定位输入框...");

            // 策略：结合 class 和 placeholder 进行精准定位，防止类名混淆
            Locator inputBox = page.locator("input.graph-d20-search-wrapper-input")
                    .or(page.locator("input[placeholder='在此处粘贴图片网址']"));

            if (!inputBox.isVisible()) {
                System.out.println("警告：未直接找到输入框，尝试点击相机图标切换模式...");
                // 如果默认是“上传图片”模式，可能需要先点击相机图标切换到“网址”模式
                // 这里尝试点击常见的相机图标选择器，根据实际情况可能需要调整
                Locator cameraIcon = page.locator(".s_ipt_img_icon, .img-search-btn").first();
                if (cameraIcon.isVisible()) {
                    cameraIcon.click();
                    page.waitForTimeout(1000);
                }
                // 再次尝试定位
                if (!inputBox.isVisible()) {
                    throw new Exception("仍然无法找到输入框，请检查页面结构是否变化。");
                }
            }

            System.out.println("输入框已找到，正在填入 URL: " + imageUrl);
            // 清空可能存在的默认值，然后填入新 URL
            inputBox.fill("");
            inputBox.fill(imageUrl);

            // ---------------------------------------------------------
            // 5. 定位并点击按钮
            // ---------------------------------------------------------
            System.out.println("正在定位并点击'识图一下'按钮...");

            // 策略：通过 class 和文本内容双重确认
            Locator searchBtn = page.locator("span.graph-d20-search-btn")
                    .or(page.getByText("识图一下"));

            // 确保按钮可交互
            searchBtn.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));

            // 点击按钮
            searchBtn.click();

            // ---------------------------------------------------------
            // 6. 等待搜索结果
            // ---------------------------------------------------------
            System.out.println("等待搜索结果加载...");

        } catch (Exception e) {
            System.err.println("发生错误: " + e.getMessage());
            e.printStackTrace();
        }

        Set<String> uniqueLinks = new HashSet<>();
        List<String> finalLinks = new ArrayList<>();
        // 继续用户流程， 爬取相似图片url
        try{
            // 等待父容器出现
            page.waitForSelector("div.general-waterfall", new Page.WaitForSelectorOptions().setTimeout(20000.0));

            // 额外等待几秒，确保瀑布流内的子元素 (.general-imgcol) 已经渲染完成
            // 瀑布流通常是动态加载的，多等一会更稳妥
            page.waitForTimeout(3000);

            System.out.println("步骤 3: 开始提取链接...");

            // ---------------------------------------------------------
            // 步骤 4: 精准定位与提取
            // ---------------------------------------------------------

            // 1. 定位所有的列 (general-imgcol)
            List<Locator> columns = page.locator("div.general-waterfall div.general-imgcol").all();

            System.out.println("检测到 " + columns.size() + " 个图片列 (general-imgcol)。");


            // 2. 遍历每一列
            for (int i = 0; i < columns.size(); i++) {
                Locator col = columns.get(i);

                // 3. 在当前列下查找所有的 <img> 标签
                // 注意：这里使用 col.locator("img") 确保只查找当前列下的链接
                List<Locator> linksInCol = col.locator("img").all();

                for (Locator link : linksInCol) {
                    try {
                        String href = link.getAttribute("src");

                        // 过滤有效链接
                        if (href != null && !href.isEmpty()) {
                            // 百度有些链接可能是相对路径或以 # 开头，这里主要保留 http/https 开头的
                            // 如果百度返回的是相对路径，可能需要拼接域名，但通常以图搜图结果是绝对路径
                            if (href.startsWith("http://") || href.startsWith("https://")) {
                                if (uniqueLinks.add(href)) {
                                    finalLinks.add(href);
                                    // 可选：打印前几个看看
                                    if (finalLinks.size() <= 5) {
                                        System.out.println("  [找到] " + href);
                                    }
                                }
                            }
                        }
                    } catch (Exception e) {
                        // 忽略个别读取错误
                    }
                }
            }

            System.out.println("步骤 4: 提取完成！共获取 " + finalLinks.size() + " 个不重复的图片链接。");

            if (finalLinks.isEmpty()) {
                System.out.println("⚠️ 警告：未提取到任何链接。可能是页面结构微调或需要滚动加载更多。");
            } else {
                System.out.println(finalLinks.get(0));
            }

        }catch (Exception e){
            System.err.println("发生错误: " + e.getMessage());
            e.printStackTrace();
        }

        // 实际抓取到的数量
        int actualNum = finalLinks.size();
        // 根据用户请求数量，实际能够返回的数量
        int canReturnNum = Math.min(actualNum, num);
        return finalLinks.subList(0, canReturnNum);
    }

    private final String SIM_PIC_QUERY_KEY = "picture:simPic:";
    public boolean canUserQuery(Long id){

        Object obj = redisTemplate.opsForValue().get(SIM_PIC_QUERY_KEY + id);
        if (ObjectUtil.isNotNull(obj)) return false;
        else {
            redisTemplate.opsForValue().set(SIM_PIC_QUERY_KEY + id, false, 10, TimeUnit.SECONDS);
            return true;
        }
    }
}

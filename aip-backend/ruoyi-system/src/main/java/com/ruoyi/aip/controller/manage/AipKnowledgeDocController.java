package com.ruoyi.aip.controller.manage;

import java.util.HashMap;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import javax.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.aip.domain.AipKnowledgeDoc;
import com.ruoyi.aip.service.IAipKnowledgeDocService;
import com.ruoyi.common.utils.poi.ExcelUtil;
import com.ruoyi.common.core.page.TableDataInfo;
import org.springframework.web.client.RestTemplate;

/**
 * 知识库文档Controller
 * AIP扩展:文档新增/编辑后异步触发Agent向量化(RAG),删除时清理分块
 *
 * @author ruoyi
 * @date 2026-03-31
 */
@RestController
@RequestMapping("/aip/manage/doc")
public class AipKnowledgeDocController extends BaseController
{
    private static final Logger log = LoggerFactory.getLogger(AipKnowledgeDocController.class);

    @Autowired
    private IAipKnowledgeDocService aipKnowledgeDocService;

    @Value("${aip.agent.url}")
    private String agentUrl;

    @Value("${aip.agent.token:}")
    private String agentToken;

    /** 索引用HTTP客户端(向量化大文档可能耗时较长,读超时放宽到5分钟) */
    private static final RestTemplate INDEX_RT = createIndexRestTemplate();

    private static RestTemplate createIndexRestTemplate()
    {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(300000);
        return new RestTemplate(factory);
    }

    /**
     * 查询知识库文档列表
     */
    @GetMapping("/list")
    public TableDataInfo list(AipKnowledgeDoc aipKnowledgeDoc)
    {
        startPage();
        List<AipKnowledgeDoc> list = aipKnowledgeDocService.selectAipKnowledgeDocList(aipKnowledgeDoc);
        return getDataTable(list);
    }

    /**
     * 导出知识库文档列表
     */
    @Log(title = "知识库文档", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, AipKnowledgeDoc aipKnowledgeDoc)
    {
        List<AipKnowledgeDoc> list = aipKnowledgeDocService.selectAipKnowledgeDocList(aipKnowledgeDoc);
        ExcelUtil<AipKnowledgeDoc> util = new ExcelUtil<AipKnowledgeDoc>(AipKnowledgeDoc.class);
        util.exportExcel(response, list, "知识库文档数据");
    }

    /**
     * 获取知识库文档详细信息
     */
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id)
    {
        return success(aipKnowledgeDocService.selectAipKnowledgeDocById(id));
    }

    /**
     * 新增知识库文档(有文件地址时异步触发向量化)
     */
    @Log(title = "知识库文档", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody AipKnowledgeDoc aipKnowledgeDoc)
    {
        int rows = aipKnowledgeDocService.insertAipKnowledgeDoc(aipKnowledgeDoc);
        if (rows > 0 && StringUtils.isNotEmpty(aipKnowledgeDoc.getFileUrl()))
        {
            triggerIndex(aipKnowledgeDoc.getId(), aipKnowledgeDoc.getPositionId(), aipKnowledgeDoc.getFileUrl());
        }
        return toAjax(rows);
    }

    /**
     * 修改知识库文档(文件地址变化时重新向量化)
     */
    @Log(title = "知识库文档", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody AipKnowledgeDoc aipKnowledgeDoc)
    {
        int rows = aipKnowledgeDocService.updateAipKnowledgeDoc(aipKnowledgeDoc);
        if (rows > 0 && StringUtils.isNotEmpty(aipKnowledgeDoc.getFileUrl()) && aipKnowledgeDoc.getId() != null)
        {
            triggerIndex(aipKnowledgeDoc.getId(), aipKnowledgeDoc.getPositionId(), aipKnowledgeDoc.getFileUrl());
        }
        return toAjax(rows);
    }

    /**
     * 删除知识库文档(同时清理向量分块)
     */
    @Log(title = "知识库文档", businessType = BusinessType.DELETE)
	@DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids)
    {
        int rows = aipKnowledgeDocService.deleteAipKnowledgeDocByIds(ids);
        if (rows > 0)
        {
            for (Long id : ids)
            {
                triggerPurge(id);
            }
        }
        return toAjax(rows);
    }

    /** 组装带内部鉴权头的请求体(Agent端校验 X-Agent-Token,否则401) */
    private org.springframework.http.HttpEntity<HashMap<String, Object>> agentEntity(HashMap<String, Object> body)
    {
        org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
        headers.setContentType(org.springframework.http.MediaType.APPLICATION_JSON);
        if (StringUtils.isNotEmpty(agentToken))
        {
            headers.set("X-Agent-Token", agentToken);
        }
        return new org.springframework.http.HttpEntity<>(body, headers);
    }

    /** 异步触发Agent索引:先清旧分块再建新索引 */
    private void triggerIndex(Long docId, Long positionId, String fileUrl)
    {
        HashMap<String, Object> body = new HashMap<>();
        body.put("docId", docId);
        body.put("positionId", positionId);
        body.put("fileUrl", fileUrl);
        String url = agentUrl.replace("/chat", "/index");
        CompletableFuture.runAsync(() -> {
            try
            {
                ResponseEntity<String> resp = INDEX_RT.postForEntity(url, agentEntity(body), String.class);
                log.info("文档{}向量化触发完成: {}", docId, resp.getBody());
            }
            catch (Exception e)
            {
                log.warn("文档{}向量化调用失败: {}", docId, e.getMessage());
            }
        });
    }

    /** 异步触发Agent清理分块 */
    private void triggerPurge(Long docId)
    {
        HashMap<String, Object> body = new HashMap<>();
        body.put("docId", docId);
        String url = agentUrl.replace("/chat", "/purge");
        CompletableFuture.runAsync(() -> {
            try
            {
                INDEX_RT.postForEntity(url, agentEntity(body), String.class);
                log.info("文档{}分块清理完成", docId);
            }
            catch (Exception e)
            {
                log.warn("文档{}分块清理失败: {}", docId, e.getMessage());
            }
        });
    }
}

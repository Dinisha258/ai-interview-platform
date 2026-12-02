# AI面试平台 — Docker 一键部署说明

> 本套部署文件在无 Docker 的开发机上生成,**未本地实测**;发现命令/版本问题按报错微调即可。

## 前置条件

1. 安装 [Docker Desktop](https://www.docker.com/products/docker-desktop/)(Windows)
2. `aip-agent/.env` 已配置 `DEEPSEEK_API_KEY` 和 `ALIYUN_API_KEY`(本地开发机上已配好,直接沿用)

## 启动

```bash
cd ai-interview-platform
docker compose up -d --build
```

首次启动自动完成:
- MySQL 建库 `aip` 并按顺序导入全部 SQL(若依系统表 → quartz → 业务表 → 报告表 → 菜单/角色)
- MinIO 创建桶 `aip-files` 并设为可读(Agent 下载录音/文档用)
- 前端 Nginx 反代 `/prod-api` → 后端

## 访问

| 入口 | 地址 | 账号 |
|---|---|---|
| 前端 | http://localhost | admin / admin123(企业端) |
| 后端(调试) | http://localhost:9080 | — |
| MinIO控制台 | http://localhost:9001 | minioadmin / minioadmin |

## 常用命令

```bash
docker compose ps                 # 看状态
docker compose logs -f backend    # 看后端日志
docker compose down               # 停止(数据保留在volume)
docker compose down -v            # 停止并清空数据(重新初始化)
```

## 与本地手动运行的关系

- Docker 里的后端/前端/Agent 与本地手动跑的**端口冲突**(80/9080/8000),**二选一**
- 本地调试用 `start-all.bat` / IDEA;交付演示用 Docker

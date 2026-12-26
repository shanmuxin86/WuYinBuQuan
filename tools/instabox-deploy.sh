#!/bin/sh
# InstaBox 机器内一键部署五音不全服务端（测试）
set -e
cd ~
[ -d WuYinBuQuan ] || git clone --depth 1 https://github.com/shanmuxin86/WuYinBuQuan.git
cd WuYinBuQuan
mkdir -p server/data server/music
cd server
[ -f .env ] || cp .env.example .env
docker compose up -d --build
docker compose ps
echo "服务端已启动，容器端口 8787，去 InstaBox Ports 发布 8787 拿 HTTPS 地址"

# Learning Mall

基于 Java 25、Spring Boot、MySQL 和 Redis 的商城后端练习项目，包含商品查询、注册登录、购物车、下单和取消订单。

<!-- 练习：在下面用自己的话补两三句项目介绍。挑一个你亲手写过的功能，说清它解决的问题和你是怎么做的。 -->
这是做的商城后端基础项目，然后里面有几个功能比如下单回滚功能，如果购物车有一商品库存不足，那么订单回滚，所有物品扣除库存失败，库存数量恢复。
代码执行的是带条件的 UPDATE，只有当前库存够买才会扣减。比如鼠标剩 1 件，用户要买 2 件，这条 SQL 就会更新 0 行。Java 根据这个更新行数判断扣减失败。

假设先扣键盘，再扣鼠标。键盘库存已经从 10 变成 8，但事务还没提交。鼠标扣减失败后，程序调用 rollback()，键盘库存恢复到 10，这次也不会生成订单或清理购物车
## 本地启动

需要 JDK 25、Maven 3.9、MySQL 和 Redis。下列命令从项目根目录运行，PowerShell 示例使用 PowerShell 7。

### 1. 初始化 MySQL

启动 MySQL 后，用有建库、建表和写入权限的账号登录。把示例中的 root 换成你的 MySQL 用户名。

```powershell
mysql --default-character-set=utf8mb4 -h 127.0.0.1 -P 3306 -u root -p
```

在 mysql> 提示符下运行。脚本会创建 learning_mall 数据库、六张表和三件带价格的示例商品。

```sql
source sql/init.sql;
```

### 2. 配置数据库连接和 Redis

在用于启动商城的 PowerShell 窗口中设置环境变量。数据库用户名和密码用你自己的值。密码输入时会隐藏，环境变量只在当前窗口和由它启动的进程里可用。

```powershell
$env:MALL_DB_URL = 'jdbc:mysql://127.0.0.1:3306/learning_mall'
$env:MALL_DB_USERNAME = 'root'
$env:MALL_DB_PASSWORD = Read-Host 'MySQL 密码' -MaskInput
```

用 IDEA 启动时，也可以把三个变量填到运行配置中，或在项目根目录下的 config/mall-local.properties 里写入同名属性。这个本机文件已列入 .gitignore。

Redis 默认连接 127.0.0.1:6379。启动 Redis 后，可以用 redis-cli ping 检查，正常应返回 PONG。

### 3. 运行应用

从项目根目录运行 mvn spring-boot:run。也可以在 IDEA 中导入 pom.xml，使用 JDK 25 运行 LearningMallApplication，把工作目录设为项目根目录。

启动后打开 [商城首页](http://127.0.0.1:8081/)，可以在页面上注册登录、加购物车、立即购买、查询和取消订单。前端由 Spring Boot 一起提供。

打开 [商品列表](http://127.0.0.1:8081/products)。新初始化的数据库应返回商品编号 1、2、3。查看商品详情的 Redis 锁入口可访问 [商品 1](http://127.0.0.1:8081/products/1?cache=redis-lock)。

## 商品管理后台

打开 [商品管理](http://127.0.0.1:8081/admin) 后，用具有 ADMIN 角色的商城账号登录。普通用户访问管理接口会收到 HTTP 403。

在本机开发库中，先通过商城注册一个专用账号，再用具有管理权限的 MySQL 账号执行下面的 SQL。把示例用户名换成你自己的管理员账号。以前的数据库如果还没有 account_role 列，先执行 sql/08-user-role.sql。

```sql
USE learning_mall;
UPDATE mall_user SET account_role = 'ADMIN' WHERE username = '你的管理员用户名';
```

新增商品时可以直接设置单价。在商品列表里点「上传照片」可为商品上传 JPG 或 PNG，已有照片时可以替换。单张最多 5 MB，宽高各不超过 2500 像素。买家首页和商品详情会显示上传的照片。已有数据库先执行 sql/09-product-images.sql，新建库运行 init.sql 即可。

删除前需要确认。商品被购物车或订单引用时，后台会提示无法删除。


## 演示一次下单

首页和商品详情都可以点「立即购买」，输入数量后确认下单。这个入口调用 POST /orders/buy-now，沿用购物车下单的扣库存和写订单事务，保留原来的购物车。最后一件库存只能被一笔成功提交的订单扣掉，另一笔请求会收到 HTTP 409。

以下命令适用于刚初始化的数据库。启动应用后，在另一个 PowerShell 窗口执行。登录请求保存的 mallSession 会带上会话 Cookie，后面的请求用它访问自己的购物车和订单。

```powershell
$base = 'http://127.0.0.1:8081'
$credentials = @{
    username = 'demo_' + [guid]::NewGuid().ToString('N')
    password = 'demo-' + [guid]::NewGuid().ToString('N')
} | ConvertTo-Json -Compress

Invoke-RestMethod "$base/users/register" -Method Post -ContentType 'application/json' -Body $credentials
Invoke-RestMethod "$base/users/login" -Method Post -ContentType 'application/json' -Body $credentials -SessionVariable mallSession

Invoke-RestMethod "$base/cart/items" -Method Post -ContentType 'application/json' -Body '{"productId":1,"quantity":2}' -WebSession $mallSession
Invoke-RestMethod "$base/cart/checkout-preview" -WebSession $mallSession

$order = Invoke-RestMethod "$base/orders" -Method Post -WebSession $mallSession
Invoke-RestMethod "$base/orders/$($order.orderId)" -WebSession $mallSession
Invoke-RestMethod "$base/orders/$($order.orderId)/cancel" -Method Post -WebSession $mallSession
Invoke-RestMethod "$base/orders/$($order.orderId)" -WebSession $mallSession
```

两件机械键盘的结算金额应为 399.80 元。下单后详情显示 PLACED，取消后显示 CANCELLED，库存从 10 变成 8，再恢复到 10。

## 运行测试

在项目根目录运行 mvn test。测试覆盖应用启动、商品缓存命中、查库异常时释放 Redis 锁，以及库存不足时下单回滚。

## 页面图片

商品照片用于示意，来自 Unsplash。[桌面](https://images.unsplash.com/photo-1499951360447-b19be8fe80f5)、[机械键盘](https://images.unsplash.com/photo-1618384887929-16ec33fab9ef)、[鼠标](https://images.unsplash.com/photo-1527814050087-3793815479db)、[薄膜键盘](https://images.unsplash.com/photo-1541140532154-b024d705b90a)。

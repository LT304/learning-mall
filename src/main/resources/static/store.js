"use strict";

const $ = (id) => document.getElementById(id);
const grid = $("product-grid");
const panel = $("panel");
const panelBody = $("panel-body");
const money = new Intl.NumberFormat("zh-CN", { style: "currency", currency: "CNY" });
const dateFormat = new Intl.DateTimeFormat("zh-CN", { dateStyle: "medium", timeStyle: "short" });
const orderLabels = { PLACED: "已下单", CANCELLED: "已取消", LEGACY: "历史订单" };

const state = {
  user: null,
  products: [],
  keyword: "",
  category: "all",
  sort: "default",
  catalogRequest: 0,
  panelRequest: 0,
  writing: false,
  cartRequest: 0
};

function el(tag, className, text) {
  const node = document.createElement(tag);
  if (className) node.className = className;
  if (text != null) node.textContent = text;
  return node;
}

function icon(name) {
  const node = el("span", "icon " + name + "-icon");
  node.setAttribute("aria-hidden", "true");
  return node;
}

function button(label, className, onClick) {
  const node = el("button", className, label);
  node.type = "button";
  node.addEventListener("click", onClick);
  return node;
}

function actions(...children) {
  const row = el("div", "panel-actions");
  row.append(...children);
  return row;
}

async function api(path, { method = "GET", data, signal } = {}) {
  const options = { method, credentials: "same-origin", signal };
  if (data !== undefined) {
    options.headers = { "Content-Type": "application/json" };
    options.body = JSON.stringify(data);
  }
  const response = await fetch(path, options);
  if (response.status === 204) return null;
  if (response.ok) return response.json();
  const error = new Error("请求失败");
  error.status = response.status;
  throw error;
}

function friendly(error, messages = {}) {
  return messages[error.status] || {
    400: "提交的信息格式有误，请检查后重试。",
    401: "登录已失效，请重新登录。",
    404: "找不到这条记录，请刷新后再试。",
    409: "当前状态无法完成此操作。",
    503: "服务暂时繁忙，请稍后再试。"
  }[error.status] || "暂时无法连接商城，请稍后重试。";
}

let toastTimer;
function notify(message) {
  const toast = $("toast");
  toast.textContent = message;
  toast.hidden = false;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => { toast.hidden = true; }, 3400);
}

function categoryOf(name) {
  if (/键盘|keyboard/i.test(name)) return "keyboard";
  if (/鼠标|mouse/i.test(name)) return "mouse";
  return "other";
}

function categoryName(category) {
  return { keyboard: "键盘", mouse: "鼠标", other: "桌面配件" }[category];
}

function photoFor(name, decorative = false, imageUrl = null) {
  const category = categoryOf(name);
  const asset = category === "mouse" ? "mouse"
    : category === "keyboard" ? (/薄膜|slim/i.test(name) ? "slim" : "mechanical")
    : "workspace";
  const photo = el("img", "photo " + asset);
  const fallback = "/images/" + asset + ".jpg";
  photo.alt = decorative ? "" : name + (imageUrl ? "照片" : "示意图");
  if (imageUrl) {
    photo.addEventListener("error", () => {
      photo.src = fallback;
      photo.alt = decorative ? "" : name + "示意图";
    }, { once: true });
  }
  photo.src = imageUrl || fallback;
  photo.loading = "lazy";
  return photo;
}

function hasPrice(value) {
  return typeof value === "number" && Number.isFinite(value) && value >= 0;
}

function priceNode(value) {
  return hasPrice(value)
    ? el("span", "price", money.format(value))
    : el("span", "price unavailable", "暂未定价");
}

function stockText(stock) {
  return stock > 0 ? "库存 " + stock + " 件" : "已售罄";
}

function card(product) {
  const category = categoryOf(product.name);
  const item = el("article", "product-card");
  const cover = button("", "product-photo-button photo-window", () => openProduct(product.id));
  cover.setAttribute("aria-label", "查看" + product.name);
  cover.append(photoFor(product.name, true, product.imageUrl));

  const copy = el("div", "product-copy");
  const meta = el("div", "product-meta");
  meta.append(el("span", "category", categoryName(category)), el("span", null, stockText(product.stock)));
  const heading = el("h3");
  heading.append(button(product.name, "title-button", () => openProduct(product.id)));
  const bottom = el("div", "product-bottom");
  const add = button("加入购物车", "button secondary", async () => {
    add.disabled = true;
    try { await addToCart(product.id); }
    finally { add.disabled = !hasPrice(product.price) || product.stock < 1; }
  });
  add.prepend(icon("plus"));
  add.disabled = !hasPrice(product.price) || product.stock < 1;
  add.setAttribute("aria-label", "加入购物车：" + product.name);
  const buy = button("立即购买", "button", () => openBuyNow(product.id));
  buy.disabled = add.disabled;
  buy.setAttribute("aria-label", "立即购买：" + product.name);
  const buttons = el("div", "product-actions");
  buttons.append(add, buy);
  bottom.append(priceNode(product.price), buttons);
  copy.append(meta, heading, bottom);
  item.append(cover, copy);
  return item;
}

function renderCatalog() {
  let products = state.products.filter((item) =>
    state.category === "all" || categoryOf(item.name) === state.category);
  if (state.sort === "price") {
    products.sort((a, b) => (hasPrice(a.price) ? a.price : Infinity) - (hasPrice(b.price) ? b.price : Infinity));
  } else if (state.sort === "stock") {
    products.sort((a, b) => b.stock - a.stock);
  }

  $("catalog-caption").textContent = state.keyword
    ? "“" + state.keyword + "” · 找到 " + products.length + " 件商品"
    : "共 " + products.length + " 件商品";
  $("clear-search").hidden = !state.keyword;
  grid.replaceChildren(...products.map(card));
  if (!products.length) grid.append(el("div", "placeholder", "没有找到符合条件的商品。"));
}

async function loadCatalog({ quiet = false } = {}) {
  const request = ++state.catalogRequest;
  grid.setAttribute("aria-busy", "true");
  if (!quiet) {
    $("catalog-caption").textContent = "正在加载商品…";
    grid.replaceChildren(...Array.from({ length: 3 }, () => el("div", "skeleton")));
  }
  try {
    const path = state.keyword ? "/products/search?keyword=" + encodeURIComponent(state.keyword) : "/products";
    const products = await api(path);
    if (request !== state.catalogRequest) return;
    state.products = products;
    renderCatalog();
  } catch (error) {
    if (request !== state.catalogRequest) return;
    $("catalog-caption").textContent = "商品列表加载失败";
    const placeholder = el("div", "placeholder");
    placeholder.append(el("p", null, friendly(error)), button("重新加载", "button", () => loadCatalog()));
    grid.replaceChildren(placeholder);
  } finally {
    if (request === state.catalogRequest) grid.setAttribute("aria-busy", "false");
  }
}

function setUser(user) {
  state.user = user;
  $("account-label").textContent = user ? user.username : "登录";
  if (!user) setCartCount([]);
}

function setCartCount(items) {
  ++state.cartRequest;
  const count = items.reduce((total, item) => total + item.quantity, 0);
  $("cart-count").textContent = count;
  $("cart-button").setAttribute("aria-label", "购物车，共 " + count + " 件");
}

async function refreshCartCount() {
  if (!state.user) return;
  const request = ++state.cartRequest;
  try {
    const items = await api("/cart");
    if (request === state.cartRequest) setCartCount(items);
  } catch (error) {
    if (request === state.cartRequest && error.status === 401) setUser(null);
  }
}

function showPanel(title, ...children) {
  const request = ++state.panelRequest;
  $("panel-title").textContent = title;
  panelBody.replaceChildren(...children);
  if (!panel.open) panel.showModal();
  return request;
}

function panelCurrent(request) {
  return panel.open && request === state.panelRequest;
}

function panelStatus() {
  const status = el("p", "inline-status");
  status.setAttribute("aria-live", "polite");
  return status;
}

function showError(status, error, messages) {
  status.textContent = friendly(error, messages);
  status.classList.add("error");
}

function showPanelError(request, error, messages, retry) {
  if (!panelCurrent(request)) return;
  if (error.status === 401) {
    setUser(null);
    showAuth(false, retry);
    return;
  }
  const status = panelStatus();
  showError(status, error, messages);
  panelBody.replaceChildren(status);
  if (retry) panelBody.append(actions(button("重试", "button secondary", retry)));
}

function setWriting(writing) {
  state.writing = writing;
  $("panel-close").disabled = writing;
  panel.setAttribute("aria-busy", String(writing));
}

async function runPanelAction(request, status, operation, onSuccess, messages) {
  if (state.writing || !panelCurrent(request)) return;
  setWriting(true);
  status.textContent = "正在提交…";
  status.classList.remove("error");
  panelBody.querySelectorAll("button:not(:disabled), input:not(:disabled)").forEach((node) => {
    node.dataset.wasEnabled = "true";
    node.disabled = true;
  });
  try {
    const result = await operation();
    if (panelCurrent(request)) await onSuccess(result);
  } catch (error) {
    if (panelCurrent(request)) showError(status, error, messages);
  } finally {
    if (panelCurrent(request)) {
      if (status.textContent === "正在提交…") status.textContent = "";
      panelBody.querySelectorAll("[data-was-enabled]").forEach((node) => {
        node.disabled = false;
        delete node.dataset.wasEnabled;
      });
    }
    setWriting(false);
  }
}

function showAuth(register = false, onSignedIn) {
  const form = el("form", "auth-form");
  const status = panelStatus();
  const username = el("input");
  username.name = "username";
  username.required = true;
  username.maxLength = 50;
  username.autocomplete = "username";
  const userLabel = el("label", "form-label", "用户名");
  userLabel.append(username);

  const password = el("input");
  password.name = "password";
  password.type = "password";
  password.required = true;
  password.maxLength = 128;
  password.autocomplete = register ? "new-password" : "current-password";
  if (register) password.minLength = 15;
  const passwordLabel = el("label", "form-label", "密码");
  passwordLabel.append(password);
  if (register) passwordLabel.append(el("small", "panel-helper", "使用 15 至 128 个字符。"));

  const submit = el("button", "button", register ? "注册并登录" : "登录");
  submit.type = "submit";
  const switcher = el("div", "auth-switch panel-helper");
  switcher.append(
    el("span", null, register ? "已有账号？" : "还没有账号？"),
    button(register ? "去登录" : "创建账号", "text-button", () => showAuth(!register, onSignedIn))
  );
  form.append(userLabel, passwordLabel, status, submit);
  const request = showPanel(register ? "创建账号" : "登录", form, switcher);

  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    const data = { username: username.value.trim(), password: password.value };
    if (!data.username) {
      status.textContent = "请输入用户名。";
      status.classList.add("error");
      return;
    }
    await runPanelAction(request, status, async () => {
      if (register) await api("/users/register", { method: "POST", data });
      return api("/users/login", { method: "POST", data });
    }, async (user) => {
      setUser(user);
      panel.close();
      notify(register ? "账号已创建，登录成功。" : "登录成功。");
      void refreshCartCount();
      if (onSignedIn) await onSignedIn();
    }, { 401: "用户名或密码不正确。", 409: "这个用户名已经被使用。" });
  });
}

function openAccount() {
  if (!state.user) return showAuth();
  const status = panelStatus();
  const request = showPanel("我的账户", el("p", null, "当前账号：" + state.user.username), status,
    actions(button("退出登录", "button secondary", () =>
      runPanelAction(request, status, () => api("/users/logout", { method: "POST" }), () => {
        setUser(null);
        panel.close();
        notify("已退出登录。");
      }))));
}

async function addToCart(id, status) {
  if (!state.user) {
    showAuth(false, () => addToCart(id));
    return;
  }
  try {
    await api("/cart/items", { method: "POST", data: { productId: id, quantity: 1 } });
    await refreshCartCount();
    if (status?.isConnected) {
      status.textContent = "已加入购物车。";
      status.classList.remove("error");
    } else {
      notify("已加入购物车。");
    }
  } catch (error) {
    if (error.status === 401) {
      setUser(null);
      showAuth(false, () => addToCart(id));
    } else if (status?.isConnected) {
      showError(status, error, { 409: "商品数量已达到上限。" });
    } else {
      notify(friendly(error, { 409: "商品数量已达到上限。" }));
    }
  }
}

async function openProduct(id) {
  const request = showPanel("商品详情", el("p", "panel-helper", "正在加载…"));
  try {
    const product = await api("/products/" + id + "?cache=redis-lock");
    if (!panelCurrent(request)) return;
    const cover = el("div", "photo-window detail-photo");
    cover.append(photoFor(product.name, false, product.imageUrl));
    const info = el("div", "panel-total");
    info.append(priceNode(product.price), el("span", "panel-helper", stockText(product.stock)));
    const status = panelStatus();
    const add = button("加入购物车", "button secondary", async () => {
      add.disabled = true;
      try { await addToCart(id, status); }
      finally { add.disabled = !hasPrice(product.price) || product.stock < 1; }
    });
    add.disabled = !hasPrice(product.price) || product.stock < 1;
    const buy = button("立即购买", "button", () => openBuyNow(id));
    buy.disabled = add.disabled;
    $("panel-title").textContent = product.name;
    panelBody.replaceChildren(cover, info, status, actions(add, buy));
  } catch (error) {
    showPanelError(request, error, { 404: "该商品已不存在。" }, () => openProduct(id));
  }
}

async function openBuyNow(id) {
  if (!state.user) return showAuth(false, () => openBuyNow(id));

  const request = showPanel("立即购买", el("p", "panel-helper", "正在查询商品…"));
  try {
    const product = await api("/products/" + id);
    if (!panelCurrent(request)) return;

    const summary = el("div", "line-item");
    const info = el("div", "line-info");
    info.append(el("strong", null, product.name), el("small", null, stockText(product.stock)));
    summary.append(photoFor(product.name, true, product.imageUrl), info, priceNode(product.price));
    if (!hasPrice(product.price) || product.stock < 1) {
      panelBody.replaceChildren(summary, el("p", "panel-helper",
        product.stock < 1 ? "商品已售罄。" : "商品尚未定价，暂时无法购买。"));
      return;
    }

    const form = el("form", "buy-form");
    const input = el("input");
    input.name = "quantity";
    input.type = "number";
    input.min = "1";
    input.max = String(product.stock);
    input.step = "1";
    input.value = "1";
    input.required = true;
    const label = el("label", "form-label", "购买数量");
    label.append(input);

    const total = el("div", "panel-total");
    const amount = el("span", "price");
    function showTotal() {
      amount.textContent = input.validity.valid ? money.format(product.price * input.valueAsNumber) : "—";
    }
    input.addEventListener("input", showTotal);
    showTotal();
    total.append(el("strong", null, "预计金额"), amount);

    const status = panelStatus();
    const confirm = el("button", "button", "确认下单");
    confirm.type = "submit";
    const refresh = button("刷新库存", "button secondary", () => openBuyNow(id));
    form.append(summary, label, total, status, actions(refresh, confirm));
    panelBody.replaceChildren(form);

    form.addEventListener("submit", (event) => {
      event.preventDefault();
      const quantity = input.valueAsNumber;
      void runPanelAction(request, status, async () => {
        try {
          return await api("/orders/buy-now", { method: "POST", data: { productId: id, quantity } });
        } catch (error) {
          if (error.status === 401) {
            setUser(null);
            if (panelCurrent(request)) showAuth(false, () => openBuyNow(id));
          }
          if (error.status === 409) void loadCatalog({ quiet: true });
          throw error;
        }
      }, async (order) => {
        void loadCatalog({ quiet: true });
        await openOrder(order.orderId, true);
      }, { 409: "库存不足或商品暂不可购买，请刷新库存后再试。" });
    });
  } catch (error) {
    showPanelError(request, error, { 404: "该商品已不存在。" }, () => openBuyNow(id));
  }
}

async function openCart() {
  if (!state.user) return showAuth(false, openCart);
  const request = showPanel("购物车", el("p", "panel-helper", "正在加载…"));
  try {
    let preview;
    let items;
    try {
      preview = await api("/cart/checkout-preview");
      items = preview.items;
    } catch (error) {
      if (error.status !== 409) throw error;
      items = await api("/cart");
    }
    if (!panelCurrent(request)) return;
    setCartCount(items);
    if (!items.length) {
      panelBody.replaceChildren(el("p", "panel-helper", "购物车还是空的。"),
        actions(button("去逛商店", "button", () => {
          panel.close();
          $("catalog").scrollIntoView();
        })));
      return;
    }

    const status = panelStatus();
    const list = el("ul", "panel-list");
    for (const item of items) {
      const line = el("li", "line-item");
      const info = el("div", "line-info");
      info.append(el("strong", null, item.productName), el("small", null,
        hasPrice(item.unitPrice) ? money.format(item.unitPrice) + " / 件" : "单价暂不可用"));

      const url = "/cart/items/" + item.productId;
      const change = (quantity) => runPanelAction(request, status,
        () => api(url, { method: "PUT", data: { quantity } }), openCart,
        { 404: "购物车中已没有这件商品，请重新打开购物车。" });
      const stepper = el("div", "quantity");
      const minus = button("−", "", () => change(item.quantity - 1));
      minus.setAttribute("aria-label", "减少 " + item.productName + " 的数量");
      minus.disabled = item.quantity <= 1;
      const plus = button("+", "", () => change(item.quantity + 1));
      plus.setAttribute("aria-label", "增加 " + item.productName + " 的数量");
      plus.disabled = item.quantity >= 2147483647;
      stepper.append(minus, el("output", null, item.quantity), plus);
      const remove = button("移除", "text-button", () => runPanelAction(request, status,
        () => api(url, { method: "DELETE" }), openCart));
      remove.setAttribute("aria-label", "移除 " + item.productName);
      line.append(photoFor(item.productName, true), info, stepper, remove);
      list.append(line);
    }

    const total = el("div", "panel-total");
    total.append(el("strong", null, "结算金额"), priceNode(preview?.totalAmount));
    const buy = button("提交订单", "button", () => runPanelAction(request, status,
      () => api("/orders", { method: "POST" }), async (order) => {
        setCartCount([]);
        void loadCatalog({ quiet: true });
        await openOrder(order.orderId, true);
      }, { 409: "暂时无法下单。请检查商品库存、单价和购物车数量，再试一次。" }));
    buy.disabled = !preview;
    panelBody.replaceChildren(list, total, status, actions(
      button("清空购物车", "button secondary", () => runPanelAction(request, status,
        () => api("/cart/items", { method: "DELETE" }), openCart)), buy
    ));
    if (!preview) panelBody.prepend(el("p", "panel-helper", "有商品尚未设置有效价格，移除后可继续结算。"));
  } catch (error) {
    showPanelError(request, error, {}, openCart);
  }
}

function statusPill(status) {
  return el("span", "status-pill" + (status === "CANCELLED" ? " cancelled" : ""), orderLabels[status] || status);
}

function formattedDate(value) {
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? "" : dateFormat.format(date);
}

async function openOrders() {
  if (!state.user) return showAuth(false, openOrders);
  const request = showPanel("我的订单", el("p", "panel-helper", "正在加载…"));
  try {
    const orders = await api("/orders");
    if (!panelCurrent(request)) return;
    if (!orders.length) {
      panelBody.replaceChildren(el("p", "panel-helper", "还没有订单。"));
      return;
    }
    const list = el("ul", "panel-list");
    for (const order of orders) {
      const row = el("li", "line-item");
      const details = button("", "order-button", () => openOrder(order.orderId));
      const info = el("div", "line-info");
      info.append(el("strong", null, "订单 #" + order.orderId),
        el("small", null, formattedDate(order.createdAt) + " · " + money.format(order.totalAmount)));
      details.append(info, statusPill(order.status), icon("arrow"));
      row.append(details);
      list.append(row);
    }
    panelBody.replaceChildren(list);
  } catch (error) {
    showPanelError(request, error, {}, openOrders);
  }
}

async function openOrder(id, justPlaced = false) {
  if (!state.user) return showAuth(false, () => openOrder(id));
  const request = showPanel("订单 #" + id, el("p", "panel-helper", "正在加载…"));
  try {
    const order = await api("/orders/" + id);
    if (!panelCurrent(request)) return;
    const header = el("div", "panel-total");
    header.append(el("span", "panel-helper", formattedDate(order.createdAt)), statusPill(order.status));
    const list = el("ul", "panel-list");
    for (const item of order.items) {
      const row = el("li", "line-item");
      const info = el("div", "line-info");
      info.append(el("strong", null, item.productName),
        el("small", null, money.format(item.unitPrice) + " × " + item.quantity));
      row.append(photoFor(item.productName, true), info);
      list.append(row);
    }
    const total = el("div", "panel-total");
    total.append(el("strong", null, "订单金额"), priceNode(order.totalAmount));
    const status = panelStatus();
    if (justPlaced) status.textContent = "下单成功。";
    const buttons = actions(button("返回订单列表", "button secondary", openOrders));
    if (order.status === "PLACED") {
      buttons.append(button("取消订单", "button danger", () => {
        if (!window.confirm("确定要取消这笔订单吗？")) return;
        return runPanelAction(request, status, () => api("/orders/" + id + "/cancel", { method: "POST" }),
          async () => {
            void loadCatalog({ quiet: true });
            await openOrder(id);
          }, { 409: "此订单当前无法取消。" });
      }));
    }
    panelBody.replaceChildren(header, list, total, status, buttons);
  } catch (error) {
    showPanelError(request, error, {}, () => openOrder(id));
  }
}

function setCategory(value) {
  state.category = value;
  document.querySelectorAll("[data-category]").forEach((entry) =>
    entry.setAttribute("aria-pressed", String(entry.dataset.category === value)));
}

$("search-form").addEventListener("submit", (event) => {
  event.preventDefault();
  state.keyword = $("search-input").value.trim();
  setCategory("all");
  void loadCatalog();
  $("catalog").scrollIntoView();
});
$("clear-search").addEventListener("click", () => {
  $("search-input").value = "";
  state.keyword = "";
  setCategory("all");
  void loadCatalog();
});
document.querySelectorAll("[data-category]").forEach((entry) => entry.addEventListener("click", () => {
  setCategory(entry.dataset.category);
  if (grid.getAttribute("aria-busy") !== "true") renderCatalog();
}));
$("catalog-sort").addEventListener("change", (event) => {
  state.sort = event.target.value;
  if (grid.getAttribute("aria-busy") !== "true") renderCatalog();
});
$("account-button").addEventListener("click", openAccount);
$("cart-button").addEventListener("click", openCart);
$("orders-button").addEventListener("click", openOrders);
$("panel-close").addEventListener("click", () => panel.close());
panel.addEventListener("cancel", (event) => {
  if (state.writing) event.preventDefault();
});

void loadCatalog();
api("/users/me").then((user) => {
  setUser(user);
  void refreshCartCount();
}).catch(() => {});

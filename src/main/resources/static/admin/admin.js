"use strict";

const byId = (id) => document.getElementById(id);
const editor = byId("editor");
const loginForm = byId("login-form");
const productForm = byId("product-form");
const money = new Intl.NumberFormat("zh-CN", { style: "currency", currency: "CNY" });
let products = [];
let editing = null;
let refreshing = false;
let saving = false;
let noticeTimer;

function element(tag, text, className) {
  const node = document.createElement(tag);
  if (text !== undefined) node.textContent = text;
  if (className) node.className = className;
  return node;
}

async function request(path, method = "GET", body) {
  const options = { method, credentials: "same-origin", signal: AbortSignal.timeout(15000) };
  if (body instanceof FormData) {
    options.body = body;
  } else if (body !== undefined) {
    options.headers = { "Content-Type": "application/json" };
    options.body = JSON.stringify(body);
  }
  const response = await fetch(path, options);
  if (!response.ok) {
    const error = new Error("请求失败");
    error.status = response.status;
    throw error;
  }
  return response.status === 204 ? undefined : response.json();
}

function message(error) {
  return {
    400: "提交的数据格式有误，请检查后重试。",
    401: "登录已失效，请重新登录。",
    403: "此账号没有商品管理权限。",
    404: "这件商品已不存在，请刷新列表。"
  }[error.status] || "操作暂时无法完成，请稍后重试。";
}

function notify(text) {
  const notice = byId("admin-notice");
  notice.textContent = text;
  notice.hidden = false;
  clearTimeout(noticeTimer);
  noticeTimer = setTimeout(() => { notice.hidden = true; }, 4200);
}

function setAccount(user) {
  byId("session").hidden = !user;
  byId("account-name").textContent = user?.username ?? "";
}

function showGate(title, note, { login = false, retry = false } = {}) {
  if (editor.open) editor.close();
  products = [];
  byId("product-rows").replaceChildren();
  byId("dashboard").hidden = true;
  byId("gate").hidden = false;
  byId("gate").setAttribute("aria-busy", "false");
  byId("gate-title").textContent = title;
  byId("gate-note").textContent = note;
  byId("retry").hidden = !retry;
  loginForm.hidden = !login;
  loginForm.reset();
  byId("login-error").textContent = "";
}

function showLogin() {
  setAccount(null);
  showGate("管理员登录", "使用已有的商城管理员账号登录。", { login: true });
}

function handleAccess(error) {
  if (error.status === 401) {
    showLogin();
    return true;
  }
  if (error.status === 403) {
    showGate("需要管理员权限", "请退出当前账号，再用管理员账号登录。");
    return true;
  }
  return false;
}

function renderProducts() {
  const term = byId("product-search").value.trim().toLocaleLowerCase();
  const filtered = products.filter(({ id, name }) =>
    String(id).includes(term) || name.toLocaleLowerCase().includes(term));
  const rows = byId("product-rows");
  rows.replaceChildren();
  for (const product of filtered) {
    const row = element("tr");
    const name = element("td");
    const productCell = element("div", undefined, "admin-product-identity");
    if (product.imageUrl) {
      const thumbnail = element("img", undefined, "admin-thumbnail");
      thumbnail.src = product.imageUrl;
      thumbnail.alt = "";
      thumbnail.loading = "lazy";
      thumbnail.addEventListener("error", () => thumbnail.remove(), { once: true });
      productCell.append(thumbnail);
    }
    const identity = element("div");
    identity.append(element("strong", product.name), element("small", "#" + product.id));
    productCell.append(identity);
    name.append(productCell);
    const price = element("td", typeof product.price === "number" ? money.format(product.price) : "待定价");
    const stock = element("td");
    stock.append(element("span", product.stock > 0 ? product.stock + " 件" : "缺货", product.stock > 0 ? "" : "status-pill cancelled"));
    const actionCell = element("td");
    const productActions = element("div", undefined, "admin-row-actions");
    const actionOptions = [
      { mode: "stock", text: "改库存", label: "修改 " + product.name + " 的库存" },
      { mode: "price", text: "改价", label: "修改 " + product.name + " 的价格" },
      { mode: "image", text: product.imageUrl ? "换照片" : "上传照片", label: "上传 " + product.name + " 的照片" },
      { mode: "delete", text: "删除", label: "删除 " + product.name }
    ];
    for (const action of actionOptions) {
      const button = element("button", action.text,
        action.mode === "delete" ? "text-button admin-delete" : "button secondary");
      button.type = "button";
      button.setAttribute("aria-label", action.label);
      button.addEventListener("click", () => openEditor(action.mode, product));
      productActions.append(button);
    }
    actionCell.append(productActions);
    row.append(name, price, stock, actionCell);
    rows.append(row);
  }
  if (filtered.length === 0) {
    const row = element("tr");
    const empty = element("td", term ? "没有匹配的商品。" : "还没有商品，可以先新增一件。", "empty-row");
    empty.colSpan = 4;
    row.append(empty);
    rows.append(row);
  }
  byId("result-count").textContent = "显示 " + filtered.length + " 件";
  byId("product-count").textContent = products.length;
  byId("stock-count").textContent = products.reduce((sum, product) => sum + product.stock, 0);
  byId("sold-count").textContent = products.filter((product) => product.stock <= 0).length;
}

async function loadProducts() {
  if (refreshing) return;
  refreshing = true;
  byId("refresh-products").disabled = true;
  try {
    products = await request("/admin/products");
    renderProducts();
    byId("gate").hidden = true;
    byId("dashboard").hidden = false;
  } catch (error) {
    if (handleAccess(error)) return;
    if (byId("dashboard").hidden) {
      showGate("商品管理暂不可用", message(error), { retry: true });
    } else {
      notify(message(error));
    }
  } finally {
    byId("refresh-products").disabled = false;
    refreshing = false;
  }
}

async function initialize() {
  try {
    setAccount(await request("/users/me"));
    await loadProducts();
  } catch (error) {
    if (!handleAccess(error)) showGate("商城暂不可用", message(error), { retry: true });
  }
}

loginForm.addEventListener("submit", async (event) => {
  event.preventDefault();
  const button = byId("sign-in");
  const username = loginForm.elements.username.value.trim();
  if (!username) {
    byId("login-error").textContent = "请输入用户名。";
    return;
  }
  button.disabled = true;
  byId("login-error").textContent = "";
  try {
    const user = await request("/users/login", "POST", {
      username, password: loginForm.elements.password.value
    });
    loginForm.reset();
    setAccount(user);
    await loadProducts();
  } catch (error) {
    byId("login-error").textContent = error.status === 401 ? "用户名或密码有误。" : message(error);
  } finally {
    button.disabled = false;
  }
});

byId("sign-out").addEventListener("click", async () => {
  if (refreshing || saving) return;
  byId("sign-out").disabled = true;
  try {
    await request("/users/logout", "POST");
    showLogin();
  } catch (error) {
    notify(message(error));
  } finally {
    byId("sign-out").disabled = false;
  }
});

function showEditorField(name, visible) {
  byId(name + "-label").hidden = !visible;
  productForm.elements[name].disabled = !visible;
}

function openEditor(mode, product = null) {
  if (refreshing || saving || editor.open) return;
  editing = { mode, product };
  const creating = mode === "create";
  const deleting = mode === "delete";
  productForm.reset();
  byId("save-error").textContent = "";
  byId("editor-title").textContent = {
    create: "新增商品", stock: "修改库存", price: "修改单价", image: "上传照片", delete: "删除商品"
  }[mode];
  showEditorField("name", creating);
  showEditorField("stock", creating || mode === "stock");
  showEditorField("price", creating || mode === "price");
  productForm.elements.stock.value = product?.stock ?? 0;
  productForm.elements.price.value = product?.price ?? "";
  byId("editing-name").hidden = creating;
  byId("editing-name").textContent = product ? product.name + " · #" + product.id : "";
  const uploading = mode === "image";
  byId("image-fields").hidden = !uploading;
  productForm.elements.image.disabled = !uploading;
  const currentImage = byId("current-image");
  currentImage.hidden = !uploading || !product?.imageUrl;
  if (!currentImage.hidden) currentImage.src = product.imageUrl;
  else currentImage.removeAttribute("src");
  byId("delete-note").hidden = !deleting;
  const save = byId("save-product");
  save.textContent = deleting ? "确认删除" : "保存";
  save.classList.toggle("danger", deleting);
  editor.showModal();
  if (deleting) byId("cancel-editor").focus();
  else productForm.elements[creating ? "name" : mode].focus();
}

productForm.addEventListener("submit", async (event) => {
  event.preventDefault();
  if (saving || !editing) return;
  const { mode, product } = editing;
  const stock = productForm.elements.stock.valueAsNumber;
  const name = productForm.elements.name.value.trim();
  const price = productForm.elements.price.valueAsNumber;
  const saveError = byId("save-error");
  if (mode === "create" && !name) {
    saveError.textContent = "请输入商品名称。";
    return;
  }
  if (!productForm.reportValidity()) return;

  saving = true;
  const buttons = ["save-product", "cancel-editor", "close-editor"].map(byId);
  buttons.forEach((button) => { button.disabled = true; });
  saveError.textContent = "";
  try {
    let notice;
    if (mode === "delete") {
      await request("/admin/products/" + product.id, "DELETE");
      products = products.filter((item) => item.id !== product.id);
      notice = "商品已删除。";
    } else {
      let updated;
      if (mode === "create") {
        updated = await request("/products", "POST", { name, stock, price });
        byId("product-search").value = "";
        notice = "商品已新增。";
      } else if (mode === "price") {
        updated = await request("/admin/products/" + product.id + "/price", "PUT", { price });
        notice = "单价已更新。";
      } else if (mode === "image") {
        const file = productForm.elements.image.files[0];
        if (file.size > 5 * 1024 * 1024) {
          saveError.textContent = "照片不能超过 5 MB。";
          return;
        }
        const formData = new FormData();
        formData.append("image", file);
        await request("/admin/products/" + product.id + "/image", "POST", formData);
        updated = { ...product, imageUrl: "/products/" + product.id + "/image" };
        notice = "照片已更新。";
      } else {
        updated = await request("/products/" + product.id + "/stock?stock=" + stock, "POST");
        notice = "库存已更新。";
      }
      products = products.filter((item) => item.id !== updated.id).concat(updated).sort((a, b) => a.id - b.id);
    }
    renderProducts();
    editor.close();
    byId("product-search").focus();
    notify(notice);
  } catch (error) {
    if (!handleAccess(error)) {
      if (mode === "delete" && error.status === 409) {
        saveError.textContent = "商品已被购物车或订单引用，无法删除。";
      } else if (mode === "image" && error.status === 413) {
        saveError.textContent = "照片超出大小限制，请压缩后再试。";
      } else if (mode === "image" && error.status === 400) {
        saveError.textContent = "请上传宽高不超过 2500 像素的有效 JPG 或 PNG 照片。";
      } else if ((mode === "price" || mode === "create") && error.status === 400) {
        saveError.textContent = "请核对商品资料。单价须在 0 到 99999999.99 元之间，最多两位小数。";
      } else {
        saveError.textContent = message(error);
      }
    }
  } finally {
    buttons.forEach((button) => { button.disabled = false; });
    saving = false;
  }
});

byId("close-editor").addEventListener("click", () => editor.close());
byId("cancel-editor").addEventListener("click", () => editor.close());
editor.addEventListener("cancel", (event) => { if (saving) event.preventDefault(); });
byId("add-product").addEventListener("click", () => openEditor("create"));
byId("product-search").addEventListener("input", renderProducts);
byId("refresh-products").addEventListener("click", loadProducts);
byId("retry").addEventListener("click", initialize);
void initialize();

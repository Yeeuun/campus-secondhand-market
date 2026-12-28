<template>
  <div class="site-shell">
    <header class="site-header">
      <div class="header-inner">
        <RouterLink to="/orders" class="brand" aria-label="校园闲集，返回我的订单">
          <span class="brand-mark" aria-hidden="true"><span></span><span></span><span></span></span>
          <span class="brand-copy"><strong>校园闲集</strong><small>让闲置，再遇见需要</small></span>
        </RouterLink>
        <nav class="top-nav" aria-label="主导航">
          <span class="nav-placeholder" title="团队商品模块接入后开放">逛逛闲置</span>
          <RouterLink to="/orders" class="nav-link active" aria-current="page">我的订单</RouterLink>
        </nav>
        <div class="header-end"><span class="header-pill">校园二手交易平台</span></div>
      </div>
    </header>
    <main class="page-container"><RouterView /></main>
    <footer class="site-footer"><span>校园闲集 · 让每件好物继续发光</span><span>M04 订单页面开发预览</span></footer>
  </div>
</template>

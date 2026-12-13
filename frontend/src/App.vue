<template>
  <div class="min-h-screen flex flex-col">
    <!-- 顶部毛玻璃导航 -->
    <header class="bg-white/85 backdrop-blur-md border-b border-slate-200/80 sticky top-0 z-30">
      <div class="max-w-7xl mx-auto px-4 sm:px-6 py-3 flex flex-wrap items-center justify-between gap-3">
        <RouterLink to="/items" class="flex items-center gap-2.5">
          <div class="w-9 h-9 rounded-xl bg-gradient-to-br from-indigo-600 to-cyan-500 text-white flex items-center justify-center font-bold shadow-sm shadow-indigo-500/30 text-sm">集</div>
          <div>
            <div class="font-bold text-base text-slate-900 leading-tight">校园集市</div>
            <div class="text-[10px] text-slate-400 font-medium tracking-wide">CAMPUS MARKET · B 模块</div>
          </div>
        </RouterLink>

        <nav class="flex flex-wrap items-center gap-1 bg-slate-100/80 p-1 rounded-full text-xs sm:text-sm">
          <RouterLink to="/items" class="nav-pill" exact-active-class="nav-pill-active">首页逛逛</RouterLink>
          <RouterLink to="/items/publish" class="nav-pill" exact-active-class="nav-pill-active">发布商品</RouterLink>
          <RouterLink to="/my/items" class="nav-pill" exact-active-class="nav-pill-active">我的发布</RouterLink>
          <RouterLink to="/my/favorites" class="nav-pill" exact-active-class="nav-pill-active">我的收藏</RouterLink>
        </nav>

        <div class="flex items-center gap-2 text-xs">
          <span class="hidden sm:inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full bg-emerald-50 text-emerald-700 font-medium border border-emerald-100">
            <span class="w-1.5 h-1.5 rounded-full bg-emerald-500"></span>在线预览
          </span>
          <span class="px-2.5 py-1 rounded-full bg-slate-100 text-slate-600 font-medium">预览身份：卖家 1002</span>
        </div>
      </div>
    </header>

    <main class="flex-1 max-w-7xl w-full mx-auto px-4 sm:px-6 py-6">
      <RouterView v-slot="{ Component }">
        <component :is="Component" class="page-enter" />
      </RouterView>
    </main>

    <footer class="text-center text-[11px] text-slate-400 px-4 py-6">
      B 模块独立预览：分类与当前用户由 Vite 本地 mock，商品 / 收藏 / 上传请求转发到后端 localhost:18081
    </footer>
  </div>
</template>

<style scoped>
.nav-pill {
  padding: 0.375rem 1rem;
  border-radius: 9999px;
  font-size: 0.8125rem;
  font-weight: 500;
  color: #475569;
  transition: all 0.2s;
}
.nav-pill:hover {
  color: #0f172a;
  background: rgba(255, 255, 255, 0.65);
}
.nav-pill-active {
  background: #fff;
  color: #4338ca;
  font-weight: 600;
  box-shadow: 0 1px 2px rgba(15, 23, 42, 0.08);
}
</style>

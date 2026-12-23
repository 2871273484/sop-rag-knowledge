<template>
  <img
    class="home-hero"
    src="../assets/positive-seaside.webp"
    alt="橘猫坐在海边小镇的石墙上，望着海上的白帆"
    fetchpriority="high"
  />
</template>

<style scoped>
.home-hero {
  display: block;
  width: 100%;
  height: calc(100vh - 60px);
  height: calc(100dvh - 60px);
  object-fit: cover;
  object-position: 64% 62%;
}

@media (orientation: portrait) {
  .home-hero {
    object-position: 76% center;
  }
}
</style>

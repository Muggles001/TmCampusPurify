package local.tmcampus.purify;

/**
 * 饮水网页的清理脚本。页面由服务器下发，类名不可知，所以按可见文字定位：
 * 去掉底部入口行（使用指南、钱包、优惠券、小红花）和它下方的图片横幅。
 * 设备使用页上没有可用优惠券时收起优惠券行和“优惠规则”，有券时原样显示。
 * 每处都要求出现该页特有的文字才动手，其他页面不受影响。
 * 另外在饮水相关页面上提前取回常用下一页的代码文件。
 */
final class WaterPage {
    static final String SCRIPT = """
            (function () {
              // 提前注入时页面可能还没建好；标记记在文档上，跳转换了文档后会重新执行
              if (!document.documentElement || document.__tmPurify) return;
              document.__tmPurify = true;
              var each = function (list, fn) { Array.prototype.forEach.call(list, fn); };
              var text = function (node) { return (node.textContent || '').replace(/\\s+/g, ''); };
              var hide = function (node) { node.style.setProperty('display', 'none', 'important'); };
              var hasPicture = function (node) {
                var all = [node].concat(Array.prototype.slice.call(node.querySelectorAll('*')));
                return all.some(function (n) {
                  return /^(IMG|CANVAS|VIDEO)$/i.test(n.tagName)
                      || /url\\(/.test(getComputedStyle(n).backgroundImage);
                });
              };
              // 设备使用页自己用类名标记“没有可用优惠券”，有券时类名消失，样式随之失效
              var style = document.createElement('style');
              style.textContent = '[class*="couponSectionEmpty--"],[class*="nativeAdBox--"]{display:none!important}';
              (document.head || document.documentElement).appendChild(style);
              // “优惠规则”角标跟着优惠券行一起收起和还原
              var cleanDevice = function (body) {
                var empty = body.querySelector('[class*="couponSectionEmpty--"]');
                // 外层带底色的容器要一起收起，否则留下一条空白
                var toggle = function (n, off) {
                  if (off) {
                    hide(n);
                    n.setAttribute('data-tm-hidden', '1');
                  } else if (n.getAttribute('data-tm-hidden')) {
                    n.style.removeProperty('display');
                    n.removeAttribute('data-tm-hidden');
                  }
                };
                each(body.querySelectorAll('[class*="waterCouponContainer--"]'), function (n) {
                  toggle(n, !!n.querySelector('[class*="couponSectionEmpty--"]'));
                });
                each(body.querySelectorAll('[class*="ruleTitle--"]'), function (n) {
                  toggle(n, !!empty);
                });
              };
              var clean = function () {
                var body = document.body;
                if (!body) return;
                var whole = text(body);
                if (whole.indexOf('我的钱包') < 0 || !/扫码使用设备|常用设备/.test(whole)) return;
                var label = null;
                each(body.getElementsByTagName('*'), function (n) {
                  if (!label && !n.children.length && text(n) === '我的钱包') label = n;
                });
                if (!label) return;
                var row = label.parentElement;
                while (row && row !== body && !/使用指南|优惠券/.test(text(row))) row = row.parentElement;
                if (!row || row === body) return;
                // 连同只装着这些内容的外层面板一起收起，避免留下空白底板
                var panel = row;
                while (panel.parentElement && panel.parentElement !== body
                    && !/扫码|常用设备|空闲|使用中/.test(text(panel.parentElement))) {
                  panel = panel.parentElement;
                }
                hide(panel);
                // 横幅在入口行之后、扫码按钮之前，最多向外找三层
                for (var node = row, depth = 0; node && node !== body && depth < 3; node = node.parentElement, depth++) {
                  for (var next = node.nextElementSibling; next; next = next.nextElementSibling) {
                    if (!/扫码|我的钱包/.test(text(next)) && hasPicture(next)) hide(next);
                  }
                  if (/扫码使用设备/.test(text(node.parentElement))) break;
                }
              };
              // 观察回调在下一帧绘制之前执行，这里不能再延时，否则页面重绘时内容会闪一下
              var apply = function (records) {
                try {
                  if (document.body) cleanDevice(document.body);
                  // 入口面板只会随内容增加或文字变化出现，单纯的样式类名变化不用重找
                  var changed = !records || records.some(function (r) {
                    return r.type === 'characterData' || r.addedNodes.length;
                  });
                  if (changed) clean();
                } catch (e) { console.log('tm-purify: ' + e); }
              };
              new MutationObserver(apply).observe(document.documentElement,
                  { childList: true, subtree: true, characterData: true, attributes: true,
                    attributeFilter: ['class'] });
              apply();
              // 常用页面的代码是进到那一页才下载的，点“快速启动”等处会卡一下。趁停在饮水相关
              // 页面时按页面自带的文件清单取进缓存（缓存有效 30 天），只下载不执行
              var next = ['laundry-waterdetail-index', 'mine-order-index', 'mine-order-laundry-detail-index',
                  'wallet-home-index', 'wallet-home-main'];
              var warmed = false;
              var warm = function () {
                var manifest = window.__ICE_ASSETS_MANIFEST__;
                if (warmed || !manifest || !manifest.pages) return;
                if (!/laundry|mine-order|wallet/.test(location.pathname)) return;
                var have = {};
                performance.getEntriesByType('resource').forEach(function (e) { have[e.name] = true; });
                next.forEach(function (route) {
                  (manifest.pages[route] || []).forEach(function (file) {
                    var url = manifest.publicPath + file;
                    if (have[url]) return;
                    have[url] = true;
                    var link = document.createElement('link');
                    link.rel = 'prefetch';
                    // 页面按匿名跨域方式加载脚本，预取方式一致缓存才用得上
                    if (/\\.js$/.test(file)) link.crossOrigin = 'anonymous';
                    link.href = url;
                    document.head.appendChild(link);
                  });
                });
                warmed = true;
              };
              // 等本页自己的内容先加载完
              [800, 2500, 6000].forEach(function (ms) { setTimeout(warm, ms); });
            })();
            """;
}

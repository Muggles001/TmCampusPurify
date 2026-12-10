package local.tmcampus.purify;

/**
 * 二级网页的样式。类名后缀是构建时生成的，只匹配前缀；认不出任何已知容器的页面不做改动。
 * 只改外观，不动文字、金额和点击行为。
 */
final class WebStyle {
    private static final String TEMPLATE = """
            (function () {
              // 提前注入时页面可能还没建好；标记记在文档上，跳转换了文档后会重新执行
              if (!document.documentElement || document.__tmStyle || !/(^|\\.)confong\\.cn$/.test(location.hostname)) return;
              document.__tmStyle = true;
              var all = function (names) {
                return names.split(' ').map(function (n) { return '.tm-ios [class*="' + n + '--"]'; }).join(',');
              };
              var pages = ['[class*="guideContainer--"]', '.address-list-container, [class*="address-list-container--"]',
                  '[class*="formBox--"]', '[class*="mineOrder--"]', '[class*="SecurityAccount--"]',
                  '[class*="paymentSetting--"]', '[class*="aboutContainer--"]', '.result-box',
                  '[class*="deviceListPage--"]', '[class*="waterContainer--"]', '.wallet-page'].join(',');
              var glass = 'background:rgba(255,255,255,.66)!important;border:.5px solid rgba(255,255,255,.9)!important;'
                  + 'border-radius:18px!important;box-shadow:none!important';
              var tint = 'background:rgba(0,122,255,.12)!important;border:0!important;box-shadow:none!important;'
                  + 'color:#007aff!important';
              var solid = 'background:rgba(0,122,255,.86)!important;border:0!important;box-shadow:none!important;'
                  + 'color:#fff!important;border-radius:16px!important';
              var rule = function (selector, body) { return selector + '{' + body + '}'; };
              var css = [
                // 底色和色球。body 必须透明，否则会盖住层级为负的色球
                rule('html.tm-ios', 'background:#f2f2f7!important'),
                rule('html.tm-ios body', 'background:transparent!important'),
                rule('html.tm-ios body::before', 'content:"";position:fixed;left:-20%;top:-15%;width:140%;height:130%;'
                    + 'z-index:-1;pointer-events:none;background:'
                    + 'radial-gradient(circle 46vw at 22% 16%,rgba(0,122,255,.15) 98%,transparent 100%),'
                    + 'radial-gradient(circle 36vw at 80% 36%,rgba(175,82,222,.10) 98%,transparent 100%),'
                    + 'radial-gradient(circle 42vw at 24% 78%,rgba(50,173,230,.14) 98%,transparent 100%);'
                    + 'animation:tm-float 16s ease-in-out infinite alternate'),
                // 顶部渐隐到底色，和应用的原生标题栏之间不出现接缝
                rule('html.tm-ios body::after', 'content:"";position:fixed;left:0;top:0;width:100%;height:16vh;'
                    + 'z-index:-1;pointer-events:none;background:linear-gradient(#f2f2f7 20%,rgba(242,242,247,0))'),
                '@keyframes tm-float{0%{transform:translate3d(0,0,0)}50%{transform:translate3d(9vw,4vh,0)}'
                    + '100%{transform:translate3d(-7vw,-3vh,0)}}',
                '@media (prefers-reduced-motion:reduce){html.tm-ios body::before{animation:none}}',
                rule(all('guideContainer address-list-container mineOrder SecurityAccount paymentSetting aboutContainer'
                        + ' deviceListPage bgContainer waterContainer')
                    + ',.tm-ios [class^="container--"],.tm-ios .address-list-container,.tm-ios .wallet-page,'
                    + '.tm-ios .wallet-home', 'background:transparent!important'),

                // 导航栏：停在顶部时透明，内容滚到下面时铺上底色
                rule(all('navigator topNavBox tabBox tabContainer couponTypeHeader')
                    + ',.tm-ios [class*="guideContainer--"] .mt-tab', 'background:transparent!important'),
                // 底下的色球在动，用毛玻璃滤镜会让这一条每帧重算，这里用接近不透明的底色
                rule('.tm-scrolled [class*="navigator--"],.tm-scrolled [class*="topNavBox--"],'
                    + '.tm-scrolled [class*="tabContainer--"]', 'background:rgba(242,242,247,.95)!important'),
                rule('.tm-scrolled [class*="deviceListPage--"] [class*="navigator--"]',
                    'background:transparent!important'),

                // 卡片之间留出间距，圆角和描边不会叠在一起
                rule(all('securityCard associationCard paymentCard laundryOrderItem infoFormItemBox formAvatarItem'
                    + ' renderType deviceItem mainCard'), glass),
                rule(all('securityCard associationCard paymentCard infoFormItemBox formAvatarItem renderType'),
                    'margin-bottom:12px!important'),
                rule(all('infoFormItemBox'), 'margin-top:0!important'),
                rule(all('cardItem renderTypeContext'), 'border-bottom-color:rgba(60,60,67,.13)!important'),
                // 原页面的内边距把内容撑出屏幕右侧，加了描边后会看出缺口
                rule(all('SecurityAccount'), 'box-sizing:border-box!important'),

                rule(all('headerTab'), 'background:rgba(120,120,128,.12)!important'),
                rule('.tm-ios [class*="headerTab--"][class*="activeTab--"]', tint),
                rule(all('guideContainer'), '--tab-active-color:#007aff;--tab-active-line-color:#007aff'),
                rule(all('addAddressButton') + ',.tm-ios .common-btn', solid),
                rule(all('ruleTitle'), 'background:rgba(255,255,255,.66)!important'),
                rule('.tm-ios .common-btn *', 'color:#fff!important'),
                rule('.tm-ios .result-box .ad-container', 'display:none!important'),

                // 设备列表：原本是蓝底白字，换成浅底后文字和图标改深色
                rule('.tm-ios [class*="deviceListPage--"] [class*="deviceName--"]', 'color:#000!important'),
                rule(all('backIcon rightChildrenIcon'), 'filter:brightness(0)'),
                rule(all('initNumber'), 'color:#3c3c43!important;border-color:rgba(60,60,67,.3)!important'),
                rule(all('selectWarp'), tint),
                rule('.tm-ios [class*="selectWarp--"] *', 'color:#007aff!important'),
                rule(all('businessTimeText moreTime moreTimeText') + ',.tm-ios [class*="moreTime--"] span',
                    'color:#6c6c72!important;opacity:1!important'),
                // 常用设备卡片后面的装饰底图会透过半透明卡片，一并去掉
                rule(all('backgroundCard'), 'display:none!important'),
                rule(all('topSection'), 'background-image:none!important'),
                rule(all('viewAllText'), 'color:#007aff!important'),
                rule(all('actionButton startBtn reserveBtn'), tint),
                rule(all('actionText'), 'color:#007aff!important'),
                rule('.tm-ios .laundryFooter', 'background:transparent!important'),
                rule('.tm-ios .laundryFooter .scanButton', solid),

                // 设备使用：插画高度由脚本按屏幕余量决定，让解锁按钮不用滚动就能点到
                rule(all('waterWallet'), 'height:auto!important;margin-bottom:12px!important;'
                    + 'padding-bottom:0!important'),
                rule(all('walletBox'), glass),
                rule(all('showerBody'), 'min-height:0!important'),
                rule('html.tm-ios [class*="showerBody--"] [class*="deviceContent--"][class]',
                    'background:transparent!important;margin-top:0!important;border-radius:0!important;'
                    + 'min-height:0!important;padding-top:12px!important'),
                rule('html.tm-ios [class*="showerBody--"] [class*="deviceContent--"] [class*="topAddress--"][class]'
                    + '[class]', glass + ';margin:0 3.2vw!important'),
                rule(all('deviceBusinessTime'), 'background:rgba(0,122,255,.12)!important'),
                rule('html.tm-ios [class*="deviceContent--"] [class*="centerDeviceBox--"][class]',
                    'min-height:0!important;background:transparent!important'),
                rule('html.tm-ios [class*="showerBody--"] [class*="deviceContent--"] [class*="deviceImageBox--"][class]'
                    + '[class]', 'display:flex!important;justify-content:center!important;align-items:center!important;'
                    + 'height:var(--tm-art, 60vw)!important;min-height:0!important;padding:0!important;'
                    + 'background:none!important'),
                rule(all('deviceImageBox') + ' [class*="deviceShadow--"]', 'display:none!important'),
                rule('.tm-ios .tm-cat', 'width:86vw;height:100%'),
                rule('.tm-ios .tm-cat svg', 'display:block;width:100%;height:100%'),
                // 这页标题和返回箭头原本是蓝底上的白色，换浅底后改深色
                rule('.tm-ios [class*="waterContainer--"] [class*="navigator--"] *', 'color:#000!important'),
                rule('html.tm-ios [class*="deviceContent--"] [class*="deviceImageBox--"][class][class]',
                    'margin-bottom:var(--tm-gap, 0px)!important'),
                rule(all('waterCouponContainer'), 'margin-top:0!important'),
                rule(all('waterCouponContent'), glass),
                rule(all('unlockButton'), solid),

                // 余额
                rule('.tm-ios .wallet-page [class*="nav-left"]', 'color:#000!important'),
                rule('.tm-ios .wallet-page .title-item', 'color:#6c6c72!important'),
                rule('.tm-ios .wallet-page .title-item.active', 'color:#000!important'),
                rule('.tm-ios .wallet-card-container,.tm-ios .wallet-flow', glass),
                rule('.tm-ios .wallet-home .wallet-flow', 'margin-left:auto!important;margin-right:auto!important'),
                rule('.tm-ios .wallet-home .recharge-btn', solid),
                rule('.tm-ios .wallet-home .rules,.tm-ios .wallet-home .suit-business-type,'
                    + '.tm-ios .wallet-home .wallet-flow-withdraw', tint),
                rule('.tm-ios .wallet-home .usable-tips,.tm-ios .wallet-home .usable-description',
                    'background:rgba(0,122,255,.07)!important;box-shadow:none!important'),

                // 进饮水页时的加载提示晚 0.8 秒才露面，网络正常就看不到转圈；提示层仍在，照样挡住误触
                rule(['.mt-message--loading', '.mt-message[class*="CommonLoadingWarp"]',
                        '.mt-message--loading~.mt-message-mask', '.mt-message[class*="CommonLoadingWarp"]~.mt-message-mask']
                        .map(function (s) { return 'html.tm-entering ' + s; }).join(),
                    'animation:tm-late .18s ease .8s both!important'),
                '@keyframes tm-late{from{opacity:0}to{opacity:1}}',
                rule('.tm-ios [class*="showerBody--"]', 'animation:tm-late .2s ease'),

                // 网页扫码：和应用自带的扫码页一样用黑底
                rule('html.tm-scan,html.tm-scan body,html.tm-scan [class*="scanCode--scanCode--"],'
                    + 'html.tm-scan [class*="scanCode--optionsBox--"]', 'background:#000!important'),
                rule('html.tm-scan [class*="scanCode--scanBorder--"]', 'border-color:#fff!important'),
                rule('html.tm-scan [class*="scanCode--iconBox--"]', 'background:rgba(255,255,255,.18)!important'),
                rule('html.tm-scan [class*="scanCode--iconBox--"] *,html.tm-scan [class*="scanCode--text--"]',
                    'color:#fff!important')
              ].join('');
              var style = document.createElement('style');
              style.textContent = css;
              (document.head || document.documentElement).appendChild(style);

              var root = document.documentElement;
              // 上面按类名处理不到的浅色卡片，按实际底色统一成半透明。弹层需要不透明，不处理
              var overlays = ['modal', 'popup', 'mask', 'dialog', 'toast', 'drawer', 'picker', 'Modal', 'Popup',
                  'Dialog', 'scanCode--'].map(function (n) { return '[class*="' + n + '"]'; }).join(',');
              var checked = new WeakMap();
              var channels = function (el) {
                return (getComputedStyle(el).backgroundColor.match(/[\\d.]+/g) || []).map(Number);
              };
              var covered = function (el) {
                for (var p = el.parentElement; p && p !== document.body; p = p.parentElement) {
                  var c = channels(p);
                  if (c.length === 4 && c[3] > .5 && c[3] < .8 && c[0] > 235) return true;
                }
                return false;
              };
              var sweep = function () {
                if (!root.classList.contains('tm-ios') || !document.body) return;
                Array.prototype.forEach.call(document.body.getElementsByTagName('*'), function (el) {
                  var key = el.getAttribute('class') || '';
                  if (checked.get(el) === key) return;
                  var box = el.getBoundingClientRect();
                  if (!box.width || !box.height) return;
                  checked.set(el, key);
                  var c = channels(el);
                  if (c.length < 3 || (c.length === 4 && c[3] < .94) || Math.min(c[0], c[1], c[2]) < 236) return;
                  if (box.width < innerWidth * .2 || box.height < 24) return;
                  if (getComputedStyle(el).position === 'fixed' || el.closest(overlays)) return;
                  var plain = box.height >= innerHeight * .7 || covered(el);
                  el.style.setProperty('background-color', plain ? 'transparent' : 'rgba(255,255,255,.66)',
                      'important');
                });
              };
              var queued = false;
              // 一帧内的多次节点变化合并处理一次；在下一帧绘制前执行，新内容不会先露出原样式
              var later = function () {
                if (queued) return;
                queued = true;
                requestAnimationFrame(function () {
                  queued = false;
                  update();
                  fit();
                  sweep();
                });
              };
              var mark = function (name, on) {
                if (root.classList.contains(name) !== on) root.classList.toggle(name, on);
              };
              var page = null;
              var cat = '__CAT__';
              // 设备使用页：插画换成黑猫接水。按钮和说明的下沿停在屏高 89% 处，方便单手按；
              // 插画占掉上面的余量，到了上限还有富余就在插画下方留白
              var fit = function () {
                if (document.hidden || !root.classList.contains('tm-ios')) return;
                var art = document.querySelector('[class*="deviceImageBox--"]');
                var button = document.querySelector('[class*="bottomButtonBox--"]');
                if (!art || !button) return;
                // 下拉刷新时内容整体下移，这时量出来的位置不算数
                var pull = document.querySelector('.adm-pull-to-refresh-head');
                if (pull && pull.getBoundingClientRect().height > 1) return;
                if (!art.querySelector('.tm-cat')) {
                  var holder = document.createElement('div');
                  holder.className = 'tm-cat';
                  holder.setAttribute('aria-hidden', 'true');
                  holder.innerHTML = cat;
                  art.appendChild(holder);
                }
                var page = art.closest('[class*="waterContainer--"]');
                var scrolled = document.scrollingElement.scrollTop + (page ? page.scrollTop : 0);
                var spare = innerHeight * .89 - (button.getBoundingClientRect().bottom + scrolled);
                var now = art.getBoundingClientRect().height;
                var gap = parseFloat(root.style.getPropertyValue('--tm-gap')) || 0;
                var room = now + gap + spare;
                var want = Math.round(Math.max(innerWidth * .34, Math.min(innerWidth * .82, room)));
                var rest = Math.round(Math.max(0, room - want));
                if (Math.abs(want - now) > 1 || Math.abs(rest - gap) > 1) {
                  root.style.setProperty('--tm-art', want + 'px');
                  root.style.setProperty('--tm-gap', rest + 'px');
                }
              };
              // 顶部安全区高度、余额和优惠券都是后来才定的，且不一定引起节点变化，
              // 所以在设备使用页上每半秒量一次；其他页面不开
              var fitting = 0;
              addEventListener('resize', fit);
              // “刚进页面”持续几秒，碰一下屏幕就结束：用户操作引起的加载要立刻有反馈
              var settling = 0;
              var settled = function () {
                clearTimeout(settling);
                mark('tm-entering', false);
              };
              document.addEventListener('pointerdown', settled, true);
              var update = function () {
                var found = document.querySelector(pages);
                if (found !== page) {
                  page = found;
                  mark('tm-scrolled', false);
                  var device = !!found && found.matches('[class*="waterContainer--"]');
                  if (device && !fitting) fitting = setInterval(fit, 500);
                  if (!device && fitting) {
                    clearInterval(fitting);
                    fitting = 0;
                  }
                  if (found && found.matches('[class*="deviceListPage--"],[class*="waterContainer--"]')) {
                    clearTimeout(settling);
                    mark('tm-entering', true);
                    settling = setTimeout(settled, 4000);
                  }
                }
                mark('tm-ios', !!found);
                mark('tm-scan', !!document.querySelector('[class*="scanCode--scanCode--"]'));
              };
              new MutationObserver(later).observe(root, { childList: true, subtree: true });
              // 样式表晚到时底色才会确定
              addEventListener('load', later);
              update();
              later();
              // 页面多用内部滚动容器，所以在捕获阶段监听
              document.addEventListener('scroll', function (e) {
                var box = e.target === document ? document.scrollingElement : e.target;
                if (box && box.scrollHeight - box.clientHeight > 8) mark('tm-scrolled', box.scrollTop > 4);
              }, true);
            })();
            """;

    static final String SCRIPT = TEMPLATE.replace("__CAT__", CatArt.SVG.replace("\n", ""));
}

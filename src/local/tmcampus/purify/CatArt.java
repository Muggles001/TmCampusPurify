package local.tmcampus.purify;

/** 设备使用页中间的动画：黑猫在饮水机前接水、喝水，4.8 秒一轮。不能含单引号，会嵌进脚本字符串。 */
final class CatArt {
    static final String SVG = """
            <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 400 340">
            <style>
            .tm-a{animation-duration:4.8s;animation-iteration-count:infinite;animation-timing-function:ease-in-out}
            .tm-cup{animation-name:tm-cup;transform-origin:214px 232px}
            .tm-fill{animation-name:tm-fill;animation-timing-function:linear;transform-origin:214px 258px}
            .tm-stream{animation-name:tm-stream;animation-timing-function:linear}
            .tm-flow{animation:tm-flow .4s linear infinite}
            .tm-open{animation-name:tm-open}
            .tm-shut{animation-name:tm-shut;opacity:0}
            .tm-lid{animation-name:tm-blink;transform-origin:140px 140px}
            .tm-head{animation-name:tm-head;transform-origin:134px 200px}
            .tm-tail{animation:tm-tail 2.4s ease-in-out infinite;transform-origin:96px 292px}
            .tm-drop{animation:tm-drop 1.6s ease-in infinite}
            @keyframes tm-cup{0%,56%{transform:translate(0,0) rotate(0)}68%,84%{transform:translate(-62px,-30px) rotate(-26deg)}96%,100%{transform:translate(0,0) rotate(0)}}
            @keyframes tm-fill{0%,13%{transform:scaleY(.02)}52%,68%{transform:scaleY(1)}84%,100%{transform:scaleY(.02)}}
            @keyframes tm-stream{0%,9%{opacity:0}13%,50%{opacity:1}54%,100%{opacity:0}}
            @keyframes tm-flow{to{stroke-dashoffset:-24}}
            @keyframes tm-open{0%,63%{opacity:1}66%,86%{opacity:0}89%,100%{opacity:1}}
            @keyframes tm-shut{0%,63%{opacity:0}66%,86%{opacity:1}89%,100%{opacity:0}}
            @keyframes tm-blink{0%,3%{transform:scaleY(1)}5%{transform:scaleY(.1)}7%,32%{transform:scaleY(1)}34%{transform:scaleY(.1)}36%,100%{transform:scaleY(1)}}
            @keyframes tm-head{0%,58%{transform:rotate(0)}70%,82%{transform:rotate(-7deg)}94%,100%{transform:rotate(0)}}
            @keyframes tm-tail{0%,100%{transform:rotate(-9deg)}50%{transform:rotate(11deg)}}
            @keyframes tm-drop{0%{transform:translateY(0);opacity:0}15%{opacity:1}100%{transform:translateY(26px);opacity:0}}
            @media (prefers-reduced-motion:reduce){.tm-a,.tm-tail,.tm-drop,.tm-flow{animation:none!important}}
            </style>
            <defs>
            <linearGradient id="tm-body" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#ffffff"/><stop offset="1" stop-color="#d6e9ff"/></linearGradient>
            <linearGradient id="tm-blue" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#5ab0ff"/><stop offset="1" stop-color="#007aff"/></linearGradient>
            <clipPath id="tm-glass"><path d="M196 208 H232 L228 254 Q227 258 222 258 H206 Q201 258 200 254 Z"/></clipPath>
            </defs>
            <!-- 台面和影子 -->
            <ellipse cx="200" cy="312" rx="176" ry="16" fill="#007aff" opacity=".08"/>
            <ellipse cx="200" cy="312" rx="128" ry="10" fill="#007aff" opacity=".08"/>
            <!-- 饮水机 -->
            <rect x="238" y="72" width="116" height="236" rx="24" fill="url(#tm-body)" stroke="#bcd8fb" stroke-width="2"/>
            <rect x="238" y="72" width="116" height="52" rx="24" fill="url(#tm-blue)"/>
            <rect x="238" y="100" width="116" height="24" fill="url(#tm-blue)"/>
            <rect x="258" y="138" width="76" height="30" rx="10" fill="#e8f3ff"/>
            <circle cx="278" cy="153" r="7" fill="#ff6b6b"/>
            <circle cx="314" cy="153" r="7" fill="#0a84ff"/>
            <rect x="264" y="262" width="64" height="8" rx="4" fill="#c7defa"/>
            <rect x="264" y="278" width="64" height="8" rx="4" fill="#c7defa"/>
            <!-- 出水口 -->
            <path d="M244 172 H218 Q206 172 206 184 V190 H222 V186 H244 Z" fill="url(#tm-blue)"/>
            <!-- 水柱 -->
            <g class="tm-a tm-stream" opacity="0">
            <rect x="210" y="190" width="8" height="64" rx="4" fill="#6cc3ff" opacity=".85"/>
            <path class="tm-flow" d="M214 192 V252" stroke="#e6f6ff" stroke-width="2.5" stroke-dasharray="8 16" stroke-linecap="round" fill="none"/>
            </g>
            <!-- 尾巴 -->
            <path class="tm-tail" d="M96 292 C52 304 30 272 46 242 C53 229 70 233 66 247 C60 268 76 278 104 270 Z" fill="#1d1d1f"/>
            <!-- 身体 -->
            <path d="M94 194 C74 232 66 294 92 306 C108 313 164 313 178 304 C198 292 192 232 174 194 Z" fill="#1d1d1f"/>
            <ellipse cx="112" cy="306" rx="22" ry="11" fill="#2c2c2e"/>
            <ellipse cx="160" cy="306" rx="22" ry="11" fill="#2c2c2e"/>
            <ellipse cx="135" cy="262" rx="25" ry="31" fill="#333336"/>
            <!-- 头 -->
            <g class="tm-a tm-head">
            <path d="M76 130 L70 66 Q70 56 79 61 L122 94 Z" fill="#1d1d1f"/>
            <path d="M192 130 L198 66 Q198 56 189 61 L146 94 Z" fill="#1d1d1f"/>
            <path d="M82 112 L80 76 L108 96 Z" fill="#ff9fb2"/>
            <path d="M186 112 L188 76 L160 96 Z" fill="#ff9fb2"/>
            <ellipse cx="134" cy="148" rx="70" ry="61" fill="#1d1d1f"/>
            <g class="tm-a tm-open">
            <g class="tm-a tm-lid">
            <ellipse cx="108" cy="140" rx="17" ry="19" fill="#fff"/>
            <ellipse cx="162" cy="140" rx="17" ry="19" fill="#fff"/>
            <ellipse cx="113" cy="143" rx="8.5" ry="11" fill="#111"/>
            <ellipse cx="159" cy="143" rx="8.5" ry="11" fill="#111"/>
            <circle cx="116" cy="138" r="3.4" fill="#fff"/>
            <circle cx="162" cy="138" r="3.4" fill="#fff"/>
            </g>
            </g>
            <g class="tm-a tm-shut" fill="none" stroke="#fff" stroke-width="5" stroke-linecap="round">
            <path d="M95 143 Q108 130 121 143"/>
            <path d="M149 143 Q162 130 175 143"/>
            </g>
            <path d="M130 165 H140 L135 171 Z" fill="#ff8aa0" stroke="#ff8aa0" stroke-width="3" stroke-linejoin="round"/>
            <path d="M124 178 Q129 184 135 176 Q141 184 146 178" fill="none" stroke="#fff" stroke-width="2.6" stroke-linecap="round"/>
            <ellipse cx="92" cy="170" rx="11" ry="6" fill="#ff8aa0" opacity=".55"/>
            <ellipse cx="178" cy="170" rx="11" ry="6" fill="#ff8aa0" opacity=".55"/>
            <g stroke="#d1d1d6" stroke-width="2" stroke-linecap="round" opacity=".8">
            <path d="M80 160 L48 154"/><path d="M80 172 L50 178"/><path d="M188 160 L216 154"/><path d="M188 172 L214 178"/>
            </g>
            </g>
            <!-- 杯子和捧着它的爪子 -->
            <g class="tm-a tm-cup">
            <path d="M196 208 H232 L228 254 Q227 258 222 258 H206 Q201 258 200 254 Z" fill="#ffffff" opacity=".72"/>
            <g clip-path="url(#tm-glass)">
            <g class="tm-a tm-fill">
            <rect x="192" y="216" width="44" height="42" fill="#5ebcff"/>
            <ellipse cx="214" cy="216" rx="22" ry="3" fill="#b5e2ff"/>
            </g>
            </g>
            <path d="M196 208 H232 L228 254 Q227 258 222 258 H206 Q201 258 200 254 Z" fill="none" stroke="#7fbdf5" stroke-width="3" stroke-linejoin="round"/>
            <path d="M203 216 L205 244" stroke="#fff" stroke-width="3" stroke-linecap="round" opacity=".9"/>
            <path d="M164 240 C178 228 194 232 202 240 C208 247 200 258 190 254 C180 252 168 254 164 240 Z" fill="#2c2c2e"/>
            <path d="M226 244 C232 232 246 236 244 247 C242 256 230 258 224 252 Z" fill="#2c2c2e"/>
            </g>
            <!-- 水珠 -->
            <path class="tm-drop" d="M352 190 q6 9 0 13 q-6 -4 0 -13 Z" fill="#6cc3ff" opacity="0"/>
            </svg>
            """;
}

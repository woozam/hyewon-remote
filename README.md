# 혜원리모컨

안드로이드 폰에서 Windows PC의 마우스, 한글 키보드, Chrome 영상 재생을 조작할 수 있습니다.

**[다운로드 및 설치 안내](https://woozam.github.io/hyewon-remote/)**

[Windows 설치 파일](https://github.com/woozam/hyewon-remote/releases/latest/download/HyewonSetup.exe) · [Android APK](https://github.com/woozam/hyewon-remote/releases/latest/download/HyewonRemote.apk) · [변경 내역](https://github.com/woozam/hyewon-remote/releases/latest)

## 처음 연결하기

1. Windows 10/11 PC와 Android 8 이상 휴대폰을 같은 개인 네트워크에 연결하세요.
2. PC에서 기존 휴대용 수신기를 종료한 뒤 설치 프로그램을 실행하세요. Windows 코드 서명 인증서가 없는 설치 파일입니다. 개인 네트워크에서만 UDP 41782 수신을 허용하세요.
3. PC에서 **코드 표시**를 누르고, 폰 설정에서 PC 주소와 4자리 코드를 입력해 연결하세요. 코드를 다른 사람에게 알려주지 마세요.
4. PC 창을 닫아도 트레이에서 작동합니다. 아이콘을 두 번 누르면 다시 열립니다. 완전히 종료하려면 아이콘을 우클릭하고 **종료**를 선택하세요.

## PC 핫스팟으로 직접 연결

1. 인터넷에 연결된 PC에서 **PC 핫스팟 자동 시작 및 복구**를 켜고 **접속 정보**를 확인하세요. 지원하는 PC에서는 5 GHz를 우선 사용합니다.
2. 휴대폰 Wi-Fi 설정에서 해당 네트워크에 연결하고 자동 재연결을 켜세요.
3. 앱 설정에서 **핫스팟 주소 사용**을 누르고 PC에 표시된 주소와 일치하는지 확인하세요. 처음 연결하는 PC라면 4자리 코드를 입력한 뒤 **연결**을 누르세요.

## Chrome 리모컨

Chrome 주소창에 chrome://extensions 를 입력하고 개발자 모드를 켭니다. **압축해제된 확장 프로그램을 로드합니다**를 눌러 %LOCALAPPDATA%\HyewonRemote\Chrome 폴더를 선택하세요. 마우스와 키보드만 쓰는 경우 생략할 수 있습니다.

## 업데이트와 삭제

PC 수신기는 실행 시 GitHub에서 업데이트 목록을 확인하고 서명과 해시 검증을 거친 새 버전을 설치합니다. 폰에서는 설정의 APK 받기를 통해 직접 설치합니다. 브라우저에서 받은 APK는 다운로드 목록에서 열어 주세요.

Windows 설정의 설치된 앱에서 혜원리모컨을 삭제하세요. Chrome 확장과 선택적으로 추가한 방화벽 규칙은 별도로 제거하세요. 재설치용 연결 정보는 %LOCALAPPDATA%\GlideUDP 및 HKCU\Software\GlideUDP에 남습니다.

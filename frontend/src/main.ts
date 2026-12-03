import { Component } from '@angular/core';
import { bootstrapApplication } from '@angular/platform-browser';

@Component({ selector: 'cairn-app', standalone: true, template: '<main><h1>Cairn</h1></main>' })
class App {}

bootstrapApplication(App).catch((error: unknown) => console.error(error));
